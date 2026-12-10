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
class ProjectAreaStorageTest {
    @Test fun taskAndManualOrCrewHoursHaveStableAreaAndSurviveZip(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val from=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val to=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"area-backup-").toFile()
        try{
            val d=from.dao()
            val client=Client(name="Area client")
            val p=Project(clientId=client.id,name="House 12")
            val q=p.copy(id="other",name="House 14")
            val worker=Worker(name="Worker")
            d.insertClient(client);d.insertProject(p);d.insertProject(q);d.insertWorker(worker)
            val a=ProjectArea(projectId=p.id,name="Entrance A",dueDate="2026-12-20")
            val task=SiteTask(projectId=p.id,title="Tiles",startDate="2026-12-10",endDate="2026-12-15")
            d.saveProjectArea(a,false)
            assertTrue(runCatching{d.saveProjectArea(a.copy(id="duplicate",name="ENTRANCE A"),false)}.isFailure)
            assertTrue(runCatching{d.saveTaskInArea(task.copy(projectId=q.id),false,emptyList(),emptyList(),a.id)}.isFailure)
            assertTrue(d.tasks().isEmpty())
            d.saveTaskInArea(task,false,emptyList(),emptyList(),a.id)
            val s=WorkShift(workerId=worker.id,projectId=p.id,date="2026-12-10",startMinute=420,
                endMinute=600,overnight=false,breakMinutes=30)
            d.saveManualShiftsInArea(listOf(s),false,true,a.id)
            val crew=s.copy(id="crew",date="2026-12-11")
            d.saveCrewShiftInArea(crew,listOf(ShiftTaskTime(crew.id,0,task.id,task.title,150)),a.id)
            val unassigned=s.copy(id="old",date="2026-12-09")
            d.saveShift(unassigned,false)
            assertEquals(0,d.deleteProjectArea(a.id))
            val backup=File(dir,"areas.zip")
            val settings=SiteBackup.Settings("en","fi",true,null)
            SiteBackup.write(backup,from,dir,settings)
            assertEquals(settings,backup.inputStream().use{SiteBackup.restore(it,to,dir,dir)})
            val restored=to.dao()
            assertEquals(listOf(a),restored.projectAreas())
            assertEquals(listOf(SiteTaskArea(task.id,a.id)),restored.siteTaskAreas())
            assertEquals(setOf(WorkShiftArea(s.id,a.id),WorkShiftArea(crew.id,a.id)),restored.workShiftAreas().toSet())
            assertEquals(unassigned,restored.shiftById(unassigned.id))
            assertEquals(1,restored.deleteTaskRecord(task.id))
            assertEquals(1,restored.shiftTaskTimes().size)
            assertEquals(0,restored.deleteProjectArea(a.id))
        }finally{from.close();to.close();dir.deleteRecursively()}
    }
}
