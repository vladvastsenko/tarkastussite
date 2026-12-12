package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.SiteBackup
import fi.vladi.tarkastussite.BackupProfile
import fi.vladi.tarkastussite.ProfileImages
import android.graphics.Bitmap
import android.content.Context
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

    @Test fun profileArchiveRoundTripAndConflictPreflight(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val a=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val b=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"profile-backup-").toFile()
        val src=context.getSharedPreferences(dir.name+"-src",Context.MODE_PRIVATE)
        val dst=context.getSharedPreferences(dir.name+"-dst",Context.MODE_PRIVATE)
        try{
            val bitmap=Bitmap.createBitmap(10,10,Bitmap.Config.ARGB_8888)
            val image=try{ProfileImages.encode(bitmap)}finally{bitmap.recycle()}
            assertTrue(src.edit().putString("profile_first_name","Test").putString("pdf_profile_logo",image)
                .putString("pdf_profile_signature",image).putBoolean("pdf_profile_show_signature",false)
                .putString("pdf_profile_logo_side","left").putString("pdf_profile_header","Header")
                .putString("profile_phone","+358 40 123 4567").putString("profile_email","contact@example.com")
                .putBoolean("pdf_profile_show_phone",true).putBoolean("pdf_profile_show_email",false)
                .putString("site_play_shared_tree","private-uri").commit())
            val raw=BackupProfile.snapshot(src)
            assertFalse(raw.contains("private-uri"))
            assertTrue(runCatching{BackupProfile.decode("{\"site_play_shared_tree\":\"forbidden\"}")}.isFailure)
            val settings=SiteBackup.Settings("fi","en",true,null,profile=raw)
            val client=Client(name="Profile backup");a.dao().insertClient(client)
            val f=File(dir,"profile.zip");SiteBackup.write(f,a,dir,settings)
            assertTrue(dst.edit().putString("profile_first_name","Existing").commit())
            assertTrue(runCatching{f.inputStream().use{input->
                SiteBackup.restore(input,b,dir,dir){v->BackupProfile.validateRestore(dst,requireNotNull(v.profile))}
            }}.isFailure)
            assertTrue(b.dao().clients().isEmpty())
            assertTrue(dst.edit().clear().commit())
            val restored=f.inputStream().use{SiteBackup.restore(it,b,dir,dir)}
            val edit=dst.edit();BackupProfile.apply(dst,edit,requireNotNull(restored.profile));assertTrue(edit.commit())
            assertEquals("Test",dst.getString("profile_first_name",null))
            assertEquals(image,dst.getString("pdf_profile_logo",null))
            assertEquals(image,dst.getString("pdf_profile_signature",null))
            assertFalse(dst.getBoolean("pdf_profile_show_signature",true))
            assertEquals("left",dst.getString("pdf_profile_logo_side",null))
            assertEquals("+358 40 123 4567",dst.getString("profile_phone",null))
            assertEquals("contact@example.com",dst.getString("profile_email",null))
            assertTrue(dst.getBoolean("pdf_profile_show_phone",false))
            assertFalse(dst.getBoolean("pdf_profile_show_email",true))
            assertFalse(dst.contains("site_play_shared_tree"))
        }finally{
            a.close();b.close();dir.deleteRecursively();src.edit().clear().commit();dst.edit().clear().commit()
        }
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
