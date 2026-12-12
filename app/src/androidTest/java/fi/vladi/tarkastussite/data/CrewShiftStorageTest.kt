package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.SiteBackup
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CrewShiftStorageTest {
    @Test fun savesWithAllocationsAtomicallyAndPreservesHistoryThroughBackupAndTaskRemoval() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val target=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"crew-work-time-").toFile()
        try {
            val dao=source.dao()
            val client=Client(name="Crew client")
            val project=Project(clientId=client.id,name="Crew project")
            val otherProject=Project(clientId=client.id,name="Other project")
            val w=Worker(name="Worker")
            dao.insertClient(client);dao.insertProject(project);dao.insertProject(otherProject);dao.insertWorker(w)
            val task=SiteTask(projectId=project.id,title="Task",startDate="2026-12-09",endDate="2026-12-09")
            dao.insertTask(task)
            val s=WorkShift(workerId=w.id,projectId=project.id,date="2026-12-09",startMinute=420,endMinute=600,overnight=false,breakMinutes=30)
            val a=ShiftTaskTime(s.id,0,task.id,task.title,90)
            val b=ShiftTaskTime(s.id,1,null,"",60)
            assertTrue(runCatching{dao.saveCrewShift(s,listOf(a,b.copy(minutes=59)))}.isFailure)
            assertTrue(runCatching{dao.saveCrewShift(s,listOf(a,b.copy(ordinal=0)))}.isFailure)
            assertTrue(runCatching{dao.saveCrewShift(s,listOf(a.copy(taskTitle=""),b))}.isFailure)
            assertTrue(dao.shifts().isEmpty())
            assertEquals(1,dao.updateTask(task.copy(projectId=otherProject.id,title="Moved task")))
            dao.saveCrewShift(s,listOf(b,a))
            assertEquals(s,dao.shiftById(s.id));assertTrue(dao.hasShiftTaskTimes(s.id))
            assertEquals(listOf(a,b),dao.shiftTaskTimes())
            val overlap=s.copy(id="overlap",startMinute=421,endMinute=601)
            assertTrue(runCatching{dao.saveCrewShift(overlap,listOf(a.copy(shiftId=overlap.id),b.copy(shiftId=overlap.id)))}.isFailure)
            assertEquals(listOf(s),dao.shifts());assertEquals(listOf(a,b),dao.shiftTaskTimes())
            assertTrue(runCatching{dao.saveShift(s.copy(endMinute=601),true)}.isFailure)
            val annotated=s.copy(notes="Reviewed")
            dao.saveShift(annotated,true)
            val corrected=annotated.copy(endMinute=630)
            val original=listOf(a,b)
            val revised=listOf(a,b.copy(minutes=90))
            val conflicting=s.copy(id="later",startMinute=620,endMinute=690,breakMinutes=0)
            dao.saveShift(conflicting,false)
            assertTrue(runCatching{dao.correctCrewShift(annotated,corrected,original,revised)}.isFailure)
            assertEquals(1,dao.deleteShift(conflicting.id))
            assertTrue(runCatching{dao.correctCrewShift(annotated,corrected,original,original)}.isFailure)
            assertEquals(annotated,dao.shiftById(s.id));assertEquals(original,dao.shiftTaskTimes())
            dao.correctCrewShift(annotated,corrected,original,revised)
            assertEquals(corrected,dao.shiftById(s.id));assertEquals(revised,dao.shiftTaskTimes())
            assertTrue(runCatching{dao.correctCrewShift(annotated,corrected,original,revised)}.isFailure)
            assertEquals(1,dao.deleteTaskRecord(task.id))
            assertEquals(revised,dao.shiftTaskTimes())
            val file=File(dir,"crew-work-time.zip")
            val settings=SiteBackup.Settings("fi","en",true,null)
            SiteBackup.write(file,source,dir,settings)
            assertEquals(settings,file.inputStream().use{SiteBackup.restore(it,target,dir,dir)})
            val restored=target.dao()
            assertEquals(listOf(corrected),restored.shifts())
            assertEquals(revised,restored.shiftTaskTimes())
            assertEquals(1,restored.deleteShift(s.id));assertTrue(restored.shiftTaskTimes().isEmpty())
        } finally {source.close();target.close();dir.deleteRecursively()}
    }
}
