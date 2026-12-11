package fi.vladi.tarkastussite

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.Project
import fi.vladi.tarkastussite.data.ProjectArea
import fi.vladi.tarkastussite.data.SiteDatabase
import fi.vladi.tarkastussite.data.Worker
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteShiftAutoStopAndroidTest {
    @Test fun delayedBackgroundReconcileSavesOneEditableShiftAndLeavesLateArrivalRunning(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=SiteDatabase.get(context);val dao=db.dao()
        val previous=CrewTimerStore.read(context)
        val client=Client(name="Auto stop client")
        val project=Project(clientId=client.id,name="Auto stop project")
        val area=ProjectArea(projectId=project.id,name="Auto stop area")
        val first=Worker(name="Auto stop worker")
        val late=Worker(name="Late arrival")
        val start=Instant.parse("2026-12-10T18:00:00Z").toEpochMilli()
        fun clock(minutes:Long,boot:Int=1)=ShiftTimer.Clock(start+minutes*60_000,minutes*60_000,boot)
        dao.insertClient(client);dao.insertProject(project);dao.saveProjectArea(area,false)
        dao.insertWorker(first);dao.insertWorker(late)
        val running=previous.start(listOf(first.id),project.id,null,clock(0),ZoneOffset.UTC,area.id)
            .start(listOf(late.id),project.id,null,clock(60),ZoneOffset.UTC,area.id)
            .pause(first.id,clock(700))
        val id=running.members.single{it.timer.workerId==first.id}.timer.id
        val lateTimer=running.members.single{it.timer.workerId==late.id}
        try{
            CrewTimerStore.save(context,running,previous)
            repeat(2){SiteShiftAutoStop.reconcile(context,clock(745,2))}
            assertEquals(lateTimer,CrewTimerStore.read(context).members.single{it.timer.workerId==late.id})
            assertFalse(CrewTimerStore.read(context).members.any{it.timer.workerId==first.id})
            val shift=requireNotNull(dao.shiftById(id))
            assertTrue(shift.overnight)
            assertEquals(6*60,shift.endMinute)
            assertEquals(20,shift.breakMinutes)
            assertEquals(700,WorkTime.minutes(shift))
            val parts=dao.shiftTaskTimesForShift(id)
            assertEquals(700,parts.single().minutes)
            assertEquals(area.id,dao.workShiftAreas().single{it.shiftId==id}.areaId)
            val corrected=shift.copy(endMinute=5*60)
            dao.correctCrewShiftInArea(shift,corrected,parts,parts.map{it.copy(minutes=640)},area.id)
            assertEquals(640,WorkTime.minutes(requireNotNull(dao.shiftById(id))))
        } finally {
            CrewTimerStore.save(context,previous,CrewTimerStore.read(context))
            db.runInTransaction(Runnable{
                dao.deleteShift(id);dao.deleteProjectArea(area.id)
                val sql=db.openHelper.writableDatabase
                for(w in listOf(first,late))sql.execSQL("DELETE FROM workers WHERE id=?",arrayOf(w.id))
                sql.execSQL("DELETE FROM projects WHERE id=?",arrayOf(project.id))
                sql.execSQL("DELETE FROM clients WHERE id=?",arrayOf(client.id))
            })
        }
    }
}
