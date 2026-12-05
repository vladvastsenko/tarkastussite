package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteDatabaseTest {
    @Test fun stableIdentityAndRelations() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        try {
            val dao=db.dao()
            val c=Client(name="Demo")
            val p=Project(clientId=c.id,name="Renovation")
            val d=DiaryEntry(projectId=p.id,date="2026-12-05",notes="Work started",workerCount=3,weather="Snow",workPerformed="Pipe installation")
            dao.insertClient(c); dao.insertProject(p); dao.insertDiary(d)
            assertEquals(1,dao.updateClient(c.copy(name="Changed")))
            assertEquals(c.id,dao.clients().single().id)
            assertEquals(c.id,dao.projects().single().clientId)
            assertEquals(p.id,dao.diary().single().projectId)
            assertEquals(d,dao.diary().single())
            assertEquals(1,dao.updateDiary(d.copy(workerCount=4)))
            assertEquals(d.id,dao.diary().single().id)
            assertEquals(4,dao.diary().single().workerCount ?: -1)
            assertTrue(runCatching { dao.insertProject(p.copy(id=java.util.UUID.randomUUID().toString(),clientId="missing")) }.isFailure)
            assertTrue(runCatching { dao.insertClient(c) }.isFailure)
        } finally { db.close() }
    }
}
