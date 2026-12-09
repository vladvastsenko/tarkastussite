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
class SiteDefectBackupTest {
    @Test fun standalonePhotosPersistInPrivateBackupAndWorkerRemovalCannotDeleteEvidence(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val directory=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"defects-").toFile()
        val source=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val target=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        try {
            val dao=source.dao()
            val client=Client(name="Fixture client")
            val project=Project(clientId=client.id,name="Fixture project")
            val worker=Worker(name="Fixture worker")
            dao.insertClient(client);dao.insertProject(project);dao.insertWorker(worker)
            val defect=SiteDefect(projectId=project.id,workerId=worker.id,date="2026-12-08",location="Fixture corridor",description="Fixture gap")
            val linked=SiteDefect(projectId=project.id,date="2026-12-08",location="",description="Standalone finding",kind="violation")
            val bytes=byteArrayOf(-1,-40,1,2,3,-1,-39)
            val photo=SiteDefectPhoto(defectId=defect.id,jpeg=bytes)
            dao.saveSiteDefect(defect,false);dao.saveSiteDefect(linked,false);dao.addSiteDefectPhoto(photo)
            assertFalse(runCatching{dao.addSiteDefectPhoto(photo.copy(id="unknown",defectId="missing"))}.isSuccess)
            val h=Handover(projectId=project.id,title="Acceptance fixture",date="2026-12-08",participants="Test",scope="Room")
            val d=HandoverDefect(handoverId=h.id,location="Room",description="Acceptance gap",action="Review",responsible="Team",dueDate=null)
            dao.insertHandover(h);dao.insertHandoverDefect(d)
            val file=File(directory,"private.zip")
            SiteBackup.write(file,source,directory,SiteBackup.Settings("en","fi",true,null))
            file.inputStream().use{SiteBackup.restore(it,target,directory,directory)}
            val restored=target.dao()
            assertEquals(defect,restored.siteDefect(defect.id))
            assertEquals(linked,restored.siteDefect(linked.id))
            assertEquals(listOf(d),restored.handoverDefects())
            assertArrayEquals(bytes,restored.siteDefectPhoto(photo.id,defect.id))
            target.openHelper.writableDatabase.execSQL("DELETE FROM workers WHERE id=?",arrayOf(worker.id))
            assertNull(restored.siteDefect(defect.id)?.workerId)
            assertArrayEquals(bytes,restored.siteDefectPhoto(photo.id,defect.id))
            assertEquals(1,restored.deleteSiteDefect(defect.id))
            assertNull(restored.siteDefectPhoto(photo.id,defect.id))
            assertEquals(listOf(d),restored.handoverDefects())
        } finally {
            source.close();target.close();directory.deleteRecursively()
        }
    }
}
