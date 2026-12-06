package fi.vladi.tarkastussite

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class CalendarNotificationTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context:Context=instrumentation.targetContext
    private val manager=context.getSystemService(NotificationManager::class.java)

    private fun enableNotifications(){
        if(Build.VERSION.SDK_INT>=33){
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName,Manifest.permission.POST_NOTIFICATIONS)
        }
        SiteCalendar.channel(context)
        assertTrue("System notifications must be enabled for this emulator test",SiteCalendar.notificationsAllowed(context))
    }

    private fun eventAt(time:LocalDateTime)=CalendarEvent(
        title="Synthetic calendar reminder",date=time.toLocalDate(),time=time.toLocalTime(),reminderMinutes=0
    )

    @Test fun overdueReminderIsPostedOnceAndCanBeDeleted(){
        enableNotifications()
        val event=eventAt(LocalDateTime.now().minusMinutes(1))
        try{
            SiteCalendar.save(context,event)
            assertTrue(SiteCalendar.read(context).single{it.id==event.id}.delivered)
            assertTrue(manager.activeNotifications.any{it.tag==event.id})
            manager.cancel(event.id,0)
            SiteCalendar.reschedule(context)
            assertFalse(manager.activeNotifications.any{it.tag==event.id})
        }finally{
            SiteCalendar.delete(context,event.id)
        }
        assertFalse(SiteCalendar.read(context).any{it.id==event.id})
    }

    @Test fun exactZeroMinuteReminderFiresThroughManifestReceiverAfterEditAndDeletion(){
        enableNotifications()
        if(Build.VERSION.SDK_INT>=31 && !SiteCalendar.exactAlarmsAllowed(context)){
            val appOps=instrumentation.uiAutomation.executeShellCommand(
                "appops set ${context.packageName} SCHEDULE_EXACT_ALARM allow"
            )
            ParcelFileDescriptor.AutoCloseInputStream(appOps).use{it.readBytes()}
        }
        assertTrue("Exact alarm access must be enabled for this emulator test",SiteCalendar.exactAlarmsAllowed(context))
        val at=LocalDateTime.now().plusSeconds(10).withNano(0)
        val edited=eventAt(at)
        val deleted=eventAt(at.plusSeconds(5))
        val expected=eventAt(at.plusSeconds(7))
        try{
            SiteCalendar.save(context,edited)
            val later=at.plusMinutes(5)
            SiteCalendar.save(context,edited.copy(date=later.toLocalDate(),time=later.toLocalTime()))
            SiteCalendar.save(context,deleted)
            SiteCalendar.delete(context,deleted.id)
            SiteCalendar.save(context,expected)
            assertFalse(manager.activeNotifications.any{it.tag==expected.id})
            val deadline=android.os.SystemClock.elapsedRealtime()+35000
            while(manager.activeNotifications.none{it.tag==expected.id} && android.os.SystemClock.elapsedRealtime()<deadline){
                Thread.sleep(100)
            }
            assertTrue("The system alarm must post a notification through CalendarReminderReceiver",
                manager.activeNotifications.any{it.tag==expected.id})
            assertFalse(manager.activeNotifications.any{it.tag==edited.id || it.tag==deleted.id})
        }finally{
            listOf(edited,deleted,expected).forEach{SiteCalendar.delete(context,it.id)}
        }
        assertFalse(manager.activeNotifications.any{it.tag==expected.id})
    }
}
