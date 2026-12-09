package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.RecordDeleteLabels
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteRecordRemovalTest {
    @Test fun protectsLinkedRecordsAndRemovesOnlyTheSelectedDiaryAndItsPhotos(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build().use { db->
            val dao=db.dao()
            val client=Client(name="Client")
            val project=Project(clientId=client.id,name="Project")
            dao.insertClient(client);dao.insertProject(project)
            val first=DiaryEntry(projectId=project.id,date="2026-12-09",notes="Target")
            val other=first.copy(id="other-diary",notes="Keep")
            dao.insertDiary(first);dao.insertDiary(other)
            val photo=DiaryPhoto(diaryId=first.id,jpeg=byteArrayOf(1))
            val retained=DiaryPhoto(diaryId=other.id,jpeg=byteArrayOf(2))
            dao.addDiaryPhoto(photo);dao.addDiaryPhoto(retained)
            dao.putPhotoMarkup(PhotoMarkup("diary",photo.id,"[]"))
            assertTrue(runCatching{dao.deleteClient(client.id)}.isFailure)
            assertTrue(runCatching{dao.deleteProject(project.id)}.isFailure)
            assertEquals(1,dao.deleteDiaryRecord(first.id))
            assertNull(dao.photoBytes(photo.id))
            assertNull(dao.photoMarkup("diary",photo.id))
            assertArrayEquals(byteArrayOf(2),dao.photoBytes(retained.id))
            assertEquals(listOf(other),dao.diary())
        }
    }

    @Test fun protectsTaskPredecessorsPostedHandoverAndNonnegativeStock(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build().use { db->
            val dao=db.dao()
            val client=Client(name="Client")
            val project=Project(clientId=client.id,name="Project")
            dao.insertClient(client);dao.insertProject(project)
            val first=SiteTask(projectId=project.id,title="First",startDate="2026-12-08",endDate="2026-12-08")
            val second=first.copy(id="second",title="Second",startDate="2026-12-09",endDate="2026-12-09")
            dao.insertTask(first);dao.insertTask(second)
            dao.insertDependencies(listOf(TaskDependency(second.id,first.id)))
            assertEquals(0,dao.deleteTaskRecord(first.id))
            assertEquals(1,dao.deleteTaskRecord(second.id))
            assertEquals(listOf(first),dao.tasks())
            assertTrue(dao.dependencies().isEmpty())
            val handover=Handover(projectId=project.id,title="Decided",date="2026-12-08",participants="P",
                scope="Room",decision="reserved",decisionDate="2026-12-08",decidedBy="P",decisionReference="Signed")
            dao.insertHandover(handover)
            val finding=HandoverDefect(handoverId=handover.id,location="Room",description="Gap",
                action="Repair",responsible="P",dueDate=null)
            dao.insertHandoverDefect(finding)
            assertEquals(0,dao.deleteHandover(handover.id))
            assertEquals(0,dao.deleteHandoverDefectRecord(finding.id))
            assertEquals(listOf(finding),dao.handoverDefects())
            val received=StockMove(projectId=project.id,material="Wood",unit="pcs",direction="in",quantity="5",date="2026-12-08")
            val used=received.copy(id="used",direction="out",quantity="3",date="2026-12-09")
            dao.saveStockMove(received);dao.saveStockMove(used)
            assertEquals(0,dao.deleteStockMovement(received.id))
            assertEquals(2,dao.stockMoves().size)
            assertEquals(1,dao.deleteStockMovement(used.id))
            assertEquals(1,dao.deleteStockMovement(received.id))
        }
    }

    @Test fun allActiveLocalesHaveConfirmationAndBlockedMessages()=assertTrue(RecordDeleteLabels.complete())
}
