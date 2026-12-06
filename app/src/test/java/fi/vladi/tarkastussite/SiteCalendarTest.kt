package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.Instant

class SiteCalendarTest {
    private val zone=ZoneId.of("Europe/Helsinki")
    private val event=CalendarEvent(title="Site inspection",date=LocalDate.of(2026,12,10),time=LocalTime.of(9,0))
    @Test fun reminderOffsets(){
        assertNull(event.reminderMillis(zone))
        assertEquals(Instant.parse("2026-12-10T07:00:00Z").toEpochMilli(),event.eventMillis(zone))
        for(minutes in listOf(0,15,60,1440,43200)){
            val v=event.copy(reminderMinutes=minutes)
            assertTrue(v.valid())
            assertEquals(v.eventMillis(zone)-minutes*60000L,v.reminderMillis(zone)!!)
        }
    }
    @Test fun pendingRemindersCanCatchUpWithoutRevivingObsoleteEvents(){
        val v=event.copy(reminderMinutes=0)
        val due=v.eventMillis(zone)
        assertEquals(due,v.eligibleReminderMillis(due-1000,zone))
        assertEquals(due,v.eligibleReminderMillis(due+30000,zone))
        assertNull(v.eligibleReminderMillis(due+3600001,zone))
        assertNull(v.copy(delivered=true).eligibleReminderMillis(due,zone))
        assertNull(v.copy(reminderMinutes=null).eligibleReminderMillis(due,zone))
    }
    @Test fun validatesLimits(){
        assertTrue(event.valid())
        assertFalse(event.copy(title=" ").valid())
        assertFalse(event.copy(reminderMinutes=-1).valid())
        assertFalse(event.copy(reminderMinutes=43201).valid())
        assertFalse(event.copy(id="invalid").valid())
        assertFalse(event.copy(notes="x".repeat(2001)).valid())
    }
    @Test fun timezoneIsReevaluated(){
        val v=event.copy(reminderMinutes=60)
        assertEquals(7200000L,v.reminderMillis(ZoneId.of("UTC"))!!-v.reminderMillis(zone)!!)
    }
    @Test fun linkedReminderFollowsSourceAndCancelsWhenClosed(){
        val d=CalendarLinks.Deadline(CalendarLinks.Kind.TASK_END,"task","task","p",LocalDate.of(2026,12,10),"Work")
        val saved=LinkedReminder.event(d,"Project","en",LocalTime.of(9,0),1440).copy(delivered=true)
        assertTrue(saved.valid())
        assertFalse(saved.copy(id=java.util.UUID.randomUUID().toString()).valid())
        assertEquals(saved,LinkedReminder.reconcile(listOf(saved),listOf(d),mapOf("p" to "Project"),"en").single())
        val moved=LinkedReminder.reconcile(listOf(saved,event),listOf(d.copy(date=d.date.plusDays(2))),mapOf("p" to "Project"),"fi")
        assertEquals(2,moved.size);assertEquals(saved.id,moved.first().id)
        assertEquals(d.date.plusDays(2),moved.first().date);assertFalse(moved.first().delivered)
        assertEquals(1440,moved.first().reminderMinutes)
        assertEquals(listOf(event),LinkedReminder.reconcile(moved,emptyList(),emptyMap(),"en"))
    }
    @Test fun calendarLabelsAreComplete(){
        assertTrue(Labels.complete())
        assertTrue(CalendarReminderLabels.complete())
        for(language in Labels.names.keys)for(key in 345..352)assertTrue(Labels.text(language,key).isNotBlank())
    }
}
