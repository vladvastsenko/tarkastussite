package fi.vladi.tarkastussite

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import fi.vladi.tarkastussite.data.SiteDatabase
import java.util.concurrent.Executors

/** One local alarm for the next individual deadline; saving always uses the deadline, not callback time. */
internal object SiteShiftAutoStop {
    private const val ACTION="fi.vladi.tarkastussite.SHIFT_AUTO_STOP"
    private val background=Executors.newSingleThreadExecutor()

    fun remaining(c:Context, now:ShiftTimer.Clock=ShiftTimerStore.clock(c)):Long? {
        val single=runCatching{ShiftTimerStore.read(c)}.getOrNull()
        val crew=runCatching{CrewTimerStore.read(c).members}.getOrDefault(emptyList())
        return (listOfNotNull(single).asSequence()+crew.asSequence().map{it.timer})
            .mapNotNull{it.remainingUntilAutoStop(now)}.minOrNull()
    }

    fun schedule(c:Context,delay:Long?=remaining(c)){
        val alarm=c.getSystemService(AlarmManager::class.java) ?: return
        val intent=Intent(c,ShiftAutoStopReceiver::class.java).setAction(ACTION)
        val flags=PendingIntent.FLAG_IMMUTABLE
        if(delay==null){
            PendingIntent.getBroadcast(c,0,intent,flags or PendingIntent.FLAG_NO_CREATE)?.let{alarm.cancel(it)}
            return
        }
        val pending=PendingIntent.getBroadcast(c,0,intent,flags or PendingIntent.FLAG_UPDATE_CURRENT)
        // Avoid a tight alarm loop in case an in-progress foreground transition lost its CAS.
        val at=SystemClock.elapsedRealtime()+delay.coerceAtLeast(1000L)
        val exact=Build.VERSION.SDK_INT<31 || alarm.canScheduleExactAlarms()
        if(exact && runCatching{alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,at,pending)}.isSuccess)return
        alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,at,pending)
    }

    /** Persist stopped drafts first. Stable shift IDs make DB insert and subsequent cleanup retryable. */
    @Synchronized fun reconcile(c:Context,now:ShiftTimer.Clock=ShiftTimerStore.clock(c)){
        val dao by lazy{SiteDatabase.get(c).dao()}
        runCatching{
            val before=ShiftTimerStore.read(c)
            if(before!=null){
                val stopped=before.stopIfDue(now)
                if(stopped!=null)ShiftTimerStore.save(c,stopped,before)
                val timer=stopped ?: before
                if(timer.autoStopped){
                    if(dao.shiftById(timer.id)==null){
                        val shift=timer.proposal() ?: return@runCatching
                        dao.saveManualShiftsInArea(listOf(shift),existing=false,batch=false,areaId=null)
                    }
                    ShiftTimerStore.clear(c,timer.id)
                }
            }
        }.onFailure{Log.w("SiteShiftAutoStop","Single shift left for retry",it)}
        runCatching{
            val before=CrewTimerStore.read(c)
            val after=before.copy(members=before.members.map{member->
                member.timer.stopIfDue(now)?.let{member.copy(timer=it)} ?: member
            })
            if(after!=before)CrewTimerStore.save(c,after,before)
            val saved=hashSetOf<String>()
            for(member in after.members.filter{it.timer.autoStopped}){
                val timer=member.timer
                runCatching{
                    if(dao.shiftById(timer.id)==null){
                        val proposal=member.proposal() ?: return@runCatching
                        val area=timer.areaId?.takeIf{dao.projectArea(it)?.projectId==timer.projectId}
                        dao.saveCrewShiftInArea(proposal.shift,crewShiftAllocations(proposal),area)
                    }
                    saved+=timer.id
                }.onFailure{Log.w("SiteShiftAutoStop","Crew shift left for retry",it)}
            }
            if(saved.isNotEmpty()){
                val current=CrewTimerStore.read(c)
                val cleaned=current.copy(members=current.members.filterNot{it.timer.autoStopped && it.timer.id in saved})
                CrewTimerStore.save(c,cleaned,current)
            }
        }.onFailure{Log.w("SiteShiftAutoStop","Crew timer transition left for retry",it)}
    }

    fun received(c:Context,finish:()->Unit){
        background.execute {
            try {
                runCatching{
                    reconcile(c)
                    schedule(c)
                }.onFailure{Log.w("SiteShiftAutoStop","Could not schedule next shift timer",it)}
            } finally { finish() }
        }
    }
}

class ShiftAutoStopReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val pending=goAsync()
        SiteShiftAutoStop.received(context.applicationContext,pending::finish)
    }
}
