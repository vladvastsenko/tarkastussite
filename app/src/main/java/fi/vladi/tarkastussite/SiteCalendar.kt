package fi.vladi.tarkastussite

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

internal data class CalendarEvent(
    val id:String=UUID.randomUUID().toString(),
    val title:String,
    val date:LocalDate,
    val time:LocalTime,
    val notes:String="",
    val reminderMinutes:Int?=null,
    val delivered:Boolean=false,
    val linkKey:String?=null
) {
    fun valid()=runCatching{UUID.fromString(id);true}.getOrDefault(false) &&
        title.isNotBlank() && title.length<=200 && notes.length<=2000 &&
        (reminderMinutes==null || reminderMinutes in 0..43200) && date.year in 1900..2100 &&
        (linkKey==null || (LinkedReminder.validKey(linkKey) && id==LinkedReminder.id(linkKey) && reminderMinutes!=null))
    fun eventMillis(zone:ZoneId=ZoneId.systemDefault())=LocalDateTime.of(date,time).atZone(zone).toInstant().toEpochMilli()
    fun reminderMillis(zone:ZoneId=ZoneId.systemDefault()):Long? =
        reminderMinutes?.let{eventMillis(zone)-it*60000L}

    // A due reminder can recover from a permission grant, restart or short delivery delay.
    // Use the same cutoff for scheduling and receiving so re-opening the app cannot lose it.
    fun eligibleReminderMillis(now:Long,zone:ZoneId=ZoneId.systemDefault()):Long? =
        reminderMillis(zone)?.takeIf{!delivered && now<=eventMillis(zone)+3600000L}
}

internal object SiteCalendar {
    private const val STORAGE="site_calendar"
    private const val EVENTS="events"
    private const val ACTION="fi.vladi.tarkastussite.CALENDAR_REMINDER"
    private const val CHANNEL="site_calendar_reminders"
    private fun prefs(c:Context)=c.getSharedPreferences(STORAGE,Context.MODE_PRIVATE)
    private fun language(c:Context)=c.getSharedPreferences("site_settings",Context.MODE_PRIVATE).getString("ui_language","en") ?: "en"

    @Synchronized fun read(c:Context):List<CalendarEvent> =
        prefs(c).getString(EVENTS,null)?.let(::decode) ?: emptyList()

    internal fun decode(raw:String):List<CalendarEvent>{
        val a=JSONArray(raw)
        require(a.length()<=1000)
        return List(a.length()){i->
            val o=a.getJSONObject(i)
            CalendarEvent(o.getString("id"),o.getString("title"),LocalDate.parse(o.getString("date")),
                LocalTime.parse(o.getString("time")),o.optString("notes"),
                if(o.isNull("reminder"))null else o.getInt("reminder"),o.optBoolean("delivered"),
                if(o.isNull("linkKey"))null else o.getString("linkKey"))
        }.also{require(it.all(CalendarEvent::valid) && it.map{v->v.id}.distinct().size==it.size)}
            .sortedWith(compareBy<CalendarEvent>{it.date}.thenBy{it.time}.thenBy{it.id})
    }
    internal fun encode(events:List<CalendarEvent>):String{
        require(events.size<=1000 && events.all(CalendarEvent::valid) && events.map{it.id}.distinct().size==events.size)
        val a=JSONArray()
        for(v in events)a.put(JSONObject().put("id",v.id).put("title",v.title).put("date",v.date.toString())
            .put("time",v.time.toString()).put("notes",v.notes).put("reminder",v.reminderMinutes ?: JSONObject.NULL)
            .put("delivered",v.delivered).apply{v.linkKey?.let{put("linkKey",it)}})
        return a.toString()
    }
    private fun write(c:Context,events:List<CalendarEvent>){
        check(prefs(c).edit().putString(EVENTS,encode(events)).commit())
    }
    @Synchronized fun snapshot(c:Context):String=encode(read(c))

    // Existing events are never silently overwritten; delivered reminders stay delivered.
    internal fun merge(current:List<CalendarEvent>,incoming:List<CalendarEvent>):List<CalendarEvent>{
        val result=current.associateBy{it.id}.toMutableMap()
        require(result.size==current.size && incoming.map{it.id}.distinct().size==incoming.size)
        for(v in incoming){
            val old=result[v.id]
            require(old==null || old.copy(delivered=false)==v.copy(delivered=false)){"Calendar event conflict"}
            result[v.id]=v.copy(delivered=v.delivered || old?.delivered==true)
        }
        return result.values.toList().also{require(it.size<=1000 && it.all(CalendarEvent::valid))}
    }
    @Synchronized fun validateRestore(c:Context,raw:String){
        merge(read(c),decode(raw))
    }
    @Synchronized fun restore(c:Context,raw:String){
        write(c,merge(read(c),decode(raw)))
        reschedule(c)
    }
    @Synchronized fun save(c:Context,event:CalendarEvent){
        require(event.valid())
        val events=read(c)
        val old=events.find{it.id==event.id}
        val v=event.copy(delivered=old?.delivered==true && old.date==event.date && old.time==event.time && old.reminderMinutes==event.reminderMinutes)
        write(c,events.filterNot{it.id==v.id}+v)
        cancel(c,v.id)
        if(old!=null && !v.delivered)c.getSystemService(NotificationManager::class.java).cancel(v.id,0)
        scheduleOrDeliver(c,v)
    }
    @Synchronized fun delete(c:Context,id:String){
        write(c,read(c).filterNot{it.id==id})
        cancel(c,id)
        c.getSystemService(NotificationManager::class.java).cancel(id,0)
    }
    /** Reconcile only explicit reminder subscriptions, not calendar display records. */
    @Synchronized fun reconcile(c:Context){
        val old=read(c)
        if(old.none{it.linkKey!=null})return
        val room=fi.vladi.tarkastussite.data.SiteDatabase.get(c)
        val (deadlines,projects)=room.runInTransaction(java.util.concurrent.Callable{
            val dao=room.dao()
            CalendarLinks.collect(dao.tasks(),dao.purchases(),dao.deliveries(),dao.safetyRounds(),dao.safetyFindings(),
                dao.handovers(),dao.handoverDefects(),dao.warranties(),dao.warrantyEvents(),
                dao.projectAreas(),dao.siteTaskAreas().associate{it.taskId to it.areaId}) to dao.projects().associate{it.id to it.name}
        })
        val next=LinkedReminder.reconcile(old,deadlines,projects,language(c))
        if(next==old)return
        write(c,next)
        val byId=next.associateBy{it.id}
        for(v in old.filter{it.linkKey!=null && byId[it.id]!=it}){
            cancel(c,v.id)
            c.getSystemService(NotificationManager::class.java).cancel(v.id,0)
            byId[v.id]?.let{scheduleOrDeliver(c,it)}
        }
    }
    private fun alarmIntent(c:Context,id:String)=Intent(c,CalendarReminderReceiver::class.java).apply{
        action=ACTION;data=Uri.parse("sitecalendar://event/"+id)
    }
    private fun pending(c:Context,id:String,flag:Int)=PendingIntent.getBroadcast(c,0,alarmIntent(c,id),flag or PendingIntent.FLAG_IMMUTABLE)
    private fun cancel(c:Context,id:String){
        pending(c,id,PendingIntent.FLAG_NO_CREATE)?.let{
            c.getSystemService(AlarmManager::class.java).cancel(it);it.cancel()
        }
    }
    fun exactAlarmsAllowed(c:Context):Boolean =
        Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun scheduleOrDeliver(c:Context,event:CalendarEvent){
        val now=System.currentTimeMillis()
        val at=event.eligibleReminderMillis(now) ?: return
        if(!notificationsAllowed(c))return // Permission grant/app resume rebuilds pending alarms.
        if(at<=now){
            deliver(c,event.id)
            return
        }
        schedule(c,event.id,at)
    }
    private fun schedule(c:Context,id:String,at:Long){
        val alarm=c.getSystemService(AlarmManager::class.java)
        val pi=requireNotNull(pending(c,id,PendingIntent.FLAG_UPDATE_CURRENT))
        if(exactAlarmsAllowed(c)){
            try{
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi)
                return
            }catch(_:SecurityException){
                // If special access changes concurrently, keep an approximate reminder.
            }
        }
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi)
    }
    @Synchronized fun reschedule(c:Context){
        for(event in read(c)){cancel(c,event.id);scheduleOrDeliver(c,event)}
    }
    fun channel(c:Context){
        val manager=c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,Labels.text(language(c),345),NotificationManager.IMPORTANCE_DEFAULT))
    }
    fun notificationsAllowed(c:Context):Boolean{
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false
        val manager=c.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
    }
    @Synchronized fun deliver(c:Context,id:String){
        val events=read(c)
        val v=events.find{it.id==id} ?: return
        val now=System.currentTimeMillis()
        val trigger=v.eligibleReminderMillis(now) ?: return
        channel(c)
        if(!notificationsAllowed(c))return
        if(trigger>now){schedule(c,v.id,trigger);return}
        val open=Intent(c,MainActivity::class.java).apply{
            flags=Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data=Uri.parse("sitecalendar://open/"+v.id)
            putExtra("calendar_day",v.date.toString())
        }
        val click=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val detail=v.date.toString()+" · "+v.time.toString()+(if(v.notes.isBlank())"" else "\n"+v.notes)
        val n=Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle(v.title).setContentText(detail).setStyle(Notification.BigTextStyle().bigText(detail))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(click).setAutoCancel(true).build()
        c.getSystemService(NotificationManager::class.java).notify(v.id,0,n)
        write(c,events.map{if(it.id==id)it.copy(delivered=true) else it})
    }
    fun receive(c:Context,intent:Intent){
        when(intent.action){
            ACTION->intent.data?.lastPathSegment?.let{id->
                if(read(c).any{it.id==id && it.linkKey!=null})reconcile(c)
                deliver(c,id)
            }
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED->if(exactAlarmsAllowed(c)){
                runCatching{reconcile(c)}
                reschedule(c)
            }
            Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED->{
                runCatching{reconcile(c)}
                reschedule(c)
            }
        }
    }
}

class CalendarReminderReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val pending=goAsync()
        val app=context.applicationContext
        executor.execute{
            try{SiteCalendar.receive(app,intent)}catch(e:Exception){android.util.Log.w("SiteCalendar","Reminder processing failed")}
            finally{pending.finish()}
        }
    }
    companion object{private val executor=java.util.concurrent.Executors.newSingleThreadExecutor()}
}
