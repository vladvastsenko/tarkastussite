package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.SiteBackup
import fi.vladi.tarkastussite.assignmentIds
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteWorkerSelectionTest {
    @Test fun assignmentsAreLinkedAndRestoredWithoutLosingTheExistingPrimaryWorker(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val target=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"site-team-").toFile()
        try {
            val dao=source.dao()
            val client=Client(name="Owner")
            val project=Project(clientId=client.id,name="Project")
            val a=Worker(name="A");val b=Worker(name="B")
            dao.insertClient(client);dao.insertWorker(a);dao.insertWorker(b)
            dao.saveProjectAndWorkers(project,false,listOf(a.id,b.id))
            assertTrue(runCatching{dao.setProjectWorkers(project.id,listOf("missing"))}.isFailure)
            assertEquals(2,dao.projectWorkers().size)
            val defect=SiteDefect(projectId=project.id,workerId=a.id,date="2026-12-09",location="Room",description="Defect")
            val task=SiteTask(projectId=project.id,workerId=a.id,title="Task",startDate="2026-12-09",endDate="2026-12-09")
            dao.saveSiteDefect(defect,false,listOf(b.id));dao.saveTask(task,false,emptyList(),listOf(b.id))
            assertTrue(runCatching{dao.deleteWorker(b.id)}.isFailure)
            val file=File(dir,"backup.zip")
            SiteBackup.write(file,source,dir,SiteBackup.Settings("en","fi",true,null))
            file.inputStream().use{SiteBackup.restore(it,target,dir,dir)}
            val restored=target.dao()
            assertEquals(setOf(a.id,b.id),restored.projectWorkers().map{it.workerId}.toSet())
            assertEquals(setOf(a.id,b.id),assignmentIds(restored.siteDefect(defect.id)?.workerId,restored.defectWorkers().map{it.workerId}))
            assertEquals(setOf(a.id,b.id),assignmentIds(restored.tasks().single().workerId,restored.taskWorkers().map{it.workerId}))
            assertEquals(1,restored.deleteTaskRecord(task.id))
            assertEquals(1,restored.deleteWorker(a.id))
            assertEquals(setOf(b.id),assignmentIds(restored.siteDefect(defect.id)?.workerId,restored.defectWorkers().map{it.workerId}))
            assertEquals(1,restored.deleteSiteDefect(defect.id))
            assertTrue(restored.defectWorkers().isEmpty())
        } finally {
            source.close();target.close();dir.deleteRecursively()
        }
    }

    @Test fun diaryWorkersCanBeEditedRestoredAndRemovedWithoutChangingTheDirectory(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val target=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"diary-crew-").toFile()
        try{
            val dao=source.dao()
            val client=Client(name="Client")
            val project=Project(clientId=client.id,name="Project")
            val a=Worker(name="Worker A")
            val b=Worker(name="Worker B")
            val c=Worker(name="Worker C")
            dao.insertClient(client);dao.insertProject(project)
            listOf(a,b,c).forEach{dao.insertWorker(it)}
            val entry=DiaryEntry(projectId=project.id,date="2026-12-09",notes="Original")
            dao.saveDiaryAndWorkers(entry,false,listOf(a.id,b.id))
            assertEquals(setOf(a.id,b.id),dao.diaryWorkers().map{it.workerId}.toSet())
            val edited=entry.copy(notes="Still here",workerCount=3)
            assertTrue(runCatching{dao.saveDiaryAndWorkers(edited,true,listOf(c.id,"missing"))}.isFailure)
            assertEquals(entry,dao.diary().single())
            assertEquals(setOf(a.id,b.id),dao.diaryWorkers().map{it.workerId}.toSet())
            dao.saveDiaryAndWorkers(edited,true,listOf(b.id,c.id))
            assertEquals(edited,dao.diary().single())
            assertTrue(runCatching{dao.deleteWorker(b.id)}.isFailure)
            val backup=java.io.File(dir,"crew.zip")
            SiteBackup.write(backup,source,dir,SiteBackup.Settings("en","en",true,null))
            backup.inputStream().use{SiteBackup.restore(it,target,dir,dir)}
            val restored=target.dao()
            assertEquals(edited,restored.diary().single())
            assertEquals(setOf(b.id,c.id),restored.diaryWorkers().map{it.workerId}.toSet())
            restored.saveDiaryAndWorkers(edited,true,emptyList())
            assertTrue(restored.diaryWorkers().isEmpty())
            restored.saveDiaryAndWorkers(edited,true,listOf(b.id,c.id))
            assertEquals(1,restored.deleteDiaryRecord(edited.id))
            assertTrue(restored.diaryWorkers().isEmpty())
            assertEquals(setOf(a.id,b.id,c.id),restored.workers().map{it.id}.toSet())
        }finally{source.close();target.close();dir.deleteRecursively()}
    }

    @Test fun multiWorkerShiftsAreSeparateAndRollbackOnAnyWorkerConflict(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        try {
            val dao=db.dao()
            val client=Client(name="Owner")
            val project=Project(clientId=client.id,name="Project")
            val a=Worker(name="A");val b=Worker(name="B")
            dao.insertClient(client);dao.insertProject(project);dao.insertWorker(a);dao.insertWorker(b)
            val first=WorkShift(workerId=a.id,projectId=project.id,date="2026-12-09",
                startMinute=420,endMinute=930,overnight=false,breakMinutes=30)
            val second=first.copy(id="second",workerId=b.id)
            dao.saveShift(second.copy(id="overlap"),false)
            assertTrue(runCatching{dao.saveNewShifts(listOf(first,second))}.isFailure)
            assertEquals(listOf("overlap"),dao.shifts().map{it.id})
            assertEquals(1,dao.deleteShift("overlap"))
            assertTrue(runCatching{dao.saveNewShifts(listOf(first,second.copy(workerId="missing")))}.isFailure)
            assertTrue(dao.shifts().isEmpty())
            dao.saveNewShifts(listOf(first,second))
            assertEquals(setOf(first,second),dao.shifts().toSet())
            dao.saveShift(first.copy(notes="Edited"),true)
            assertEquals(second,dao.shifts().first{it.workerId==b.id})
        } finally {db.close()}
    }
}
