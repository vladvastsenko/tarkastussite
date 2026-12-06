package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.*
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiaryPdfTest {
    @Test fun selectedLinkedReportAddsPagesOnlyOncePerDay(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,SiteDatabase::class.java).build()
        val file=File.createTempFile("diary-linked-", ".pdf",ctx.cacheDir)
        try{
            val dao=db.dao()
            val client=Client(name="Client")
            val project=Project(clientId=client.id,name="Project")
            val d=DiaryEntry(projectId=project.id,date="2026-12-05",notes="Manual")
            val d2=d.copy(id="second",notes="Second manual record")
            dao.insertClient(client);dao.insertProject(project);dao.insertDiary(d);dao.insertDiary(d2)
            fun pages():Int=PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)).use{it.pageCount}
            DiaryPdf.write(file,project,client,listOf(d,d2),"fi",dao)
            val baseline=pages()
            val rows=List(180){"Linked task "+it+" · "+"work description ".repeat(5)}
            val section=DiaryLinkReport.Section(DiaryLinkReport.Group.TASKS,80,rows)
            DiaryPdf.write(file,project,client,listOf(d),"fi",dao,linked=mapOf(d.date to listOf(section)))
            val single=pages()
            DiaryPdf.write(file,project,client,listOf(d,d2),"fi",dao,linked=mapOf(d.date to listOf(section)))
            assertTrue(single>1)
            assertEquals(single+1,pages())
            assertEquals(2,baseline)
            assertEquals(setOf("Manual","Second manual record"),dao.diary().map{it.notes}.toSet())
        }finally{db.close();file.delete()}
    }

    @Test fun longDiaryAndPhotosRenderWithoutDroppingPages() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,SiteDatabase::class.java).build()
        val file=File.createTempFile("diary-test-", ".pdf",ctx.cacheDir)
        try {
            val dao=db.dao()
            val client=Client(name="Asiakas")
            val project=Project(clientId=client.id,name="Putkiremontti")
            val d=DiaryEntry(projectId=project.id,date="2026-12-05",notes="Työmaapäiväkirja – tarkastus. ".repeat(1200))
            dao.insertClient(client); dao.insertProject(project); dao.insertDiary(d)
            val bitmap=Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888)
            val bytes=ByteArrayOutputStream().also { bitmap.eraseColor(Color.BLUE); check(bitmap.compress(Bitmap.CompressFormat.JPEG,80,it)) }.toByteArray()
            bitmap.recycle()
            val photo=DiaryPhoto(diaryId=d.id,jpeg=bytes)
            dao.insertPhoto(photo)
            assertArrayEquals(bytes,dao.photoBytes(photo.id))
            assertEquals(photo.id,dao.photos().single().id)
            DiaryPdf.write(file,project,client,listOf(d),"fi",dao)
            assertTrue(file.length()>0)
            PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                assertTrue(renderer.pageCount>1)
                for(i in 0 until renderer.pageCount) renderer.openPage(i).use { page ->
                    val b=Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
                    try { b.eraseColor(Color.WHITE); page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } finally { b.recycle() }
                }
            }
            assertEquals(0,dao.deletePhoto(photo.id,"wrong-diary"))
            assertEquals(1,dao.deletePhoto(photo.id,d.id))
            assertTrue(dao.photos().isEmpty())
        } finally { db.close(); file.delete() }
    }
}
