package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.SiteBackup
import fi.vladi.tarkastussite.SiteCalendar
import fi.vladi.tarkastussite.CalendarEvent
import java.time.LocalDate
import java.time.LocalTime
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteBackupTest {
    @Test fun calendarArchiveRoundTripAndConflictPreflight() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val a=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val b=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"calendar-backup-").toFile()
        try{
            val event=CalendarEvent(title="Delivery",date=LocalDate.of(2027,1,1),time=LocalTime.of(9,0),reminderMinutes=60)
            val raw=SiteCalendar.encode(listOf(event))
            val settings=SiteBackup.Settings("fi","en",true,null,calendar=raw)
            val client=Client(name="Calendar backup")
            a.dao().insertClient(client)
            val f=File(dir,"calendar.zip")
            SiteBackup.write(f,a,dir,settings)
            assertTrue(runCatching{f.inputStream().use{input->
                SiteBackup.restore(input,b,dir,dir){restored->
                    SiteCalendar.merge(listOf(event.copy(title="Conflict")),SiteCalendar.decode(requireNotNull(restored.calendar)))
                }
            }}.isFailure)
            assertTrue(b.dao().clients().isEmpty())
            val restored=f.inputStream().use{SiteBackup.restore(it,b,dir,dir)}
            assertEquals(listOf(event),SiteCalendar.decode(requireNotNull(restored.calendar)))
            assertEquals(listOf(event.copy(delivered=true)),SiteCalendar.merge(listOf(event.copy(delivered=true)),listOf(event)))
            assertEquals(listOf(client),b.dao().clients())
        }finally{a.close();b.close();dir.deleteRecursively()}
    }

    @Test fun roundTripAndNonemptyRefusal() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val a=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val b=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"backup-test-").toFile()
        try{
            val c=Client(name="Backup");val p=Project(clientId=c.id,name="Project")
            a.dao().insertClient(c);a.dao().insertProject(p)
            a.dao().insertDiary(DiaryEntry(projectId=p.id,date="2026-12-05",notes="Test"))
            val f=File(dir,"backup.zip");val settings=SiteBackup.Settings("fi","en",true,null)
            SiteBackup.write(f,a,dir,settings)
            assertEquals(settings,f.inputStream().use{SiteBackup.restore(it,b,dir,dir)})
            assertEquals(c,b.dao().clients().single());assertEquals(p,b.dao().projects().single())
            assertEquals("Test",b.dao().diary().single().notes)
            assertTrue(runCatching{f.inputStream().use{SiteBackup.restore(it,b,dir,dir)}}.isFailure)
            assertEquals(p,b.dao().projects().single())
        }finally{a.close();b.close();dir.deleteRecursively()}
    }
}
