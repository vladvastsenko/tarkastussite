package fi.vladi.tarkastussite

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class ShiftTimerTest{
    private val start=Instant.parse("2026-12-06T06:00:00Z").toEpochMilli()
    private fun c(minutes:Long,boot:Int=1)=ShiftTimer.Clock(start+minutes*60000,minutes*60000,boot)
    @Test fun pausesAndRebootAndStableProposal(){
        val timer=ShiftTimer.start("w","p",c(0),ZoneId.of("Europe/Helsinki"))
        val paused=timer.transition(c(120),true)
        val resumed=paused.transition(c(150),false)
        val stopped=resumed.transition(c(480,2),false,true)
        assertEquals(450L*60000,stopped.duration(c(900)).worked)
        val shift=requireNotNull(stopped.proposal())
        assertEquals(timer.id,shift.id);assertEquals(480,shift.startMinute);assertEquals(960,shift.endMinute)
        assertEquals(30,shift.breakMinutes);assertEquals(450,WorkTime.minutes(shift))
        assertTrue(TimerLabels.complete())
    }
    @Test fun monotonicWithinBootAndOvernight(){
        val timer=ShiftTimer.start("w","p",c(0),ZoneId.of("UTC"))
        assertEquals(60000L,timer.duration(c(1).copy(wall=start-99999)).worked)
        val night=ShiftTimer.start("w","p",ShiftTimer.Clock(Instant.parse("2026-12-06T22:00:00Z").toEpochMilli(),0,1),ZoneId.of("UTC"))
        val stopped=night.transition(ShiftTimer.Clock(night.startWall+4*3600000,4*3600000,1),false,true)
        assertTrue(requireNotNull(stopped.proposal()).overnight)
        assertNull(timer.transition(c(1441),false,true).proposal())
        assertTrue(runCatching{timer.duration(c(-1,2))}.isFailure)
    }
}
