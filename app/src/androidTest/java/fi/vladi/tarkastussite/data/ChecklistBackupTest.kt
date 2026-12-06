package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.ChecklistRules
import fi.vladi.tarkastussite.SiteBackup
import java.time.LocalDate
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChecklistBackupTest{
    @Test fun templateChangesDoNotAlterRunAndBackupPreservesBoth(){
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        val a=Room.inMemoryDatabaseBuilder(c,SiteDatabase::class.java).build()
        val b=Room.inMemoryDatabaseBuilder(c,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(c.cacheDir.toPath(),"checklist-test-").toFile()
        try{
            val client=Client(name="Client");val p=Project(clientId=client.id,name="Project")
            val dao=a.dao();dao.insertClient(client);dao.insertProject(p)
            val t=ChecklistTemplate(title="Original",items="One\nTwo")
            dao.saveChecklistTemplate(t,false)
            val run=ChecklistRules.create(t,p.id,LocalDate.of(2026,12,6)).copy(checks="10")
            dao.saveChecklistRun(run,false)
            dao.saveChecklistTemplate(t.copy(items="Changed"),true)
            assertEquals(run,dao.checklistRuns().single())
            assertTrue(runCatching{dao.saveChecklistRun(run.copy(items="Changed",checks="1"),true)}.isFailure)
            val archive=File(dir,"backup.zip")
            SiteBackup.write(archive,a,dir,SiteBackup.Settings("fi","en",true,null))
            archive.inputStream().use{SiteBackup.restore(it,b,dir,dir)}
            assertEquals(run,b.dao().checklistRuns().single())
            assertEquals("Changed",b.dao().checklistTemplates().single().items)
        }finally{a.close();b.close();dir.deleteRecursively()}
    }
}
