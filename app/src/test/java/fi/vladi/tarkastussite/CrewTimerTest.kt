package fi.vladi.tarkastussite

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class CrewTimerTest {
    private val start=Instant.parse("2026-12-09T07:00:00Z").toEpochMilli()
    private val first=CrewTask("task-a","Demolition")
    private val second=CrewTask("task-b","Waterproofing")
    private fun clock(minutes:Int,boot:Int=1,wallMinutes:Int=minutes)=
        ShiftTimer.Clock(start+wallMinutes*60_000L,minutes*60_000L,boot)
    private fun starting(task:CrewTask?=first)=
        CrewTimer().start(listOf("worker-a","worker-b"),"project",task,clock(0),ZoneOffset.UTC)

    @Test fun packetStartAndIndependentPausesTaskSwitchesAndStops() {
        var crew=starting()
        assertTrue(crew.members.all{it.timer.startWall==start && it.timer.projectId=="project"})
        crew=crew.pause("worker-a",clock(5))
            .switchTask("worker-a",second,clock(7))
            .resume("worker-a",clock(10))
            .stop("worker-a",clock(30))
        val saved=crew.members[0].proposal()!!
        assertEquals(5,saved.shift.breakMinutes)
        assertEquals(listOf(CrewWorkPortion(first,5*60_000L),CrewWorkPortion(second,20*60_000L)),saved.portions)
        assertFalse(crew.members[1].timer.stopped)
        assertNull(crew.members[1].proposal())
        crew=crew.stopAll(clock(40))
        assertEquals(saved,crew.members[0].proposal())
        val other=crew.members[1].proposal()!!
        assertEquals(listOf(CrewWorkPortion(first,40*60_000L)),other.portions)
        assertEquals(crew,crew.clearSaved("worker-a",other.shift.id))
        assertEquals(listOf("worker-b"),crew.clearSaved("worker-a",saved.shift.id).members.map{it.timer.workerId})
    }

    @Test fun codecRoundTripsOpenPausedAndStoppedMembersAcrossReboots() {
        val crew=starting(null).switchTask("worker-a",second,clock(5)).pause("worker-b",clock(6))
        val reloaded=CrewTimerCodec.decode(CrewTimerCodec.encode(crew))
        assertEquals(crew,reloaded)
        val stopped=reloaded.stopAll(clock(12,boot=2,wallMinutes=12))
        assertTrue(stopped.members.all{it.timer.stopped})
        assertEquals(stopped,CrewTimerCodec.decode(CrewTimerCodec.encode(stopped)))
        assertEquals(listOf(CrewWorkPortion(null,5*60_000L),CrewWorkPortion(second,7*60_000L)),
            stopped.members.first().proposal()!!.portions)
        assertEquals(listOf(CrewWorkPortion(null,6*60_000L)),stopped.members.last().proposal()!!.portions)
    }

    @Test fun monotonicTimeIgnoresWallAdjustmentWithinBoot() {
        val crew=starting().switchTask("worker-a",second,clock(5,wallMinutes=100))
            .stopAll(clock(15,wallMinutes=500))
        assertEquals(15,WorkTime.minutes(requireNotNull(crew.members[0].proposal()).shift))
        assertEquals(listOf(5*60_000L,10*60_000L),
            crew.members[0].proposal()!!.portions.map{it.workedMs})
    }

    @Test fun noWorkIsNotSavedEvenIfWallMinuteRoundingWouldAllowProposal() {
        val offset=55_000L
        val later=ShiftTimer.Clock(start+offset,offset,1)
        val crew=CrewTimer().start(listOf("worker-a"),"project",first,later,ZoneOffset.UTC)
            .pause("worker-a",later).stopAll(ShiftTimer.Clock(start+offset+61_000L,offset+61_000L,1))
        assertNull(crew.members.single().proposal())
        assertTrue(crew.clearSaved("worker-a",crew.members.single().timer.id).members.isEmpty())
    }

    @Test fun invalidGroupsAndCorruptPersistenceDoNotStartAnEmptyCrew() {
        val active=starting()
        assertTrue(runCatching{active.start(listOf("worker-b"),"other",null,clock(1),ZoneOffset.UTC)}.isFailure)
        assertTrue(runCatching{CrewTimer().start(listOf("same","same"),"other",null,clock(1),ZoneOffset.UTC)}.isFailure)
        assertTrue(runCatching{CrewTimer(listOf(active.members[0],active.members[0]))}.isFailure)
        assertTrue(runCatching{active.members[0].copy(portions=listOf(CrewWorkPortion(first,1)))}.isFailure)
        assertTrue(runCatching{CrewTimerCodec.decode("{\"v\":2,\"members\":[]}")}.isFailure)
        assertTrue(runCatching{CrewTimerCodec.decode("not valid json")}.isFailure)
        assertTrue(runCatching{CrewTimerCodec.decode(" ".repeat(1_048_577))}.isFailure)
        assertEquals(active,active.clearSaved("worker-a",active.members[0].timer.id))
        assertTrue(runCatching{active.stopAll(clock(1,boot=2,wallMinutes=-1))}.isFailure)
    }
}
