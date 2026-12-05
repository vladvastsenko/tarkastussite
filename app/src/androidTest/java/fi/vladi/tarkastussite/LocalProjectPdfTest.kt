package fi.vladi.tarkastussite

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.Project
import fi.vladi.tarkastussite.data.SiteDatabase
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalProjectPdfTest {
    private fun pdf(label:String):ByteArray {
        val out=ByteArrayOutputStream()
        val doc=PdfDocument()
        try{
            val page=doc.startPage(PdfDocument.PageInfo.Builder(210,297,1).create())
            page.canvas.drawColor(Color.WHITE)
            page.canvas.drawText(label,20f,20f,Paint())
            doc.finishPage(page)
            doc.writeTo(out)
        }finally{doc.close()}
        return out.toByteArray()
    }

    @Test fun plainPdfCopiesAreProjectScopedWithVerifiedBackupAndNoOverwrite(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val origin=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val restored=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"pdf-import-").toFile()
        val source=File(dir,"source").apply{check(mkdir())}
        val backupRoot=File(dir,"restored").apply{check(mkdir())}
        try{
            val dao=origin.dao()
            val client=Client(name="Synthetic");dao.insertClient(client)
            val a=Project(clientId=client.id,name="A");val b=Project(clientId=client.id,name="B")
            dao.insertProject(a);dao.insertProject(b)
            val cloud=pdf("Synthetic Cloud example")
            val pro=pdf("Synthetic Pro example")
            val x=cloud.inputStream().use{LocalProjectPdf.store(source,dao,a.id,"Object A.pdf",it)}
            val replay=cloud.inputStream().use{LocalProjectPdf.store(source,dao,a.id,"Other name.pdf",it)}
            val second=pro.inputStream().use{LocalProjectPdf.store(source,dao,a.id,"Object A.pdf",it)}
            val other=cloud.inputStream().use{LocalProjectPdf.store(source,dao,b.id,"Object B.pdf",it)}
            assertEquals(x,replay)
            assertNotEquals(x.id,second.id)
            assertNotEquals(x.id,other.id)
            assertEquals(setOf(x.id,second.id),dao.workspaceDocuments(a.id,LocalProjectPdf.SCOPE).map{it.id}.toSet())
            assertArrayEquals(cloud,WorkspaceLocalPdf.verified(source,x).readBytes())
            assertArrayEquals(pro,WorkspaceLocalPdf.verified(source,second).readBytes())
            val malformed="%PDF-1.6 truncated".toByteArray()
            assertTrue(runCatching{malformed.inputStream().use{LocalProjectPdf.store(source,dao,a.id,null,it)}}.isFailure)
            assertEquals(2,dao.workspaceDocuments(a.id,LocalProjectPdf.SCOPE).size)
            val backup=File(dir,"site.zip")
            val settings=SiteBackup.Settings("fi","en",true,null)
            SiteBackup.write(backup,origin,source,settings)
            assertEquals(settings,backup.inputStream().use{SiteBackup.restore(it,restored,backupRoot,dir)})
            assertEquals(setOf(x.id,second.id),restored.dao().workspaceDocuments(a.id,LocalProjectPdf.SCOPE).map{it.id}.toSet())
            assertArrayEquals(cloud,WorkspaceLocalPdf.verified(backupRoot,x).readBytes())
            assertArrayEquals(pro,WorkspaceLocalPdf.verified(backupRoot,second).readBytes())
            val preview=PdfPreviewPage.read(WorkspaceLocalPdf.verified(backupRoot,x),0)
            try{
                assertEquals(1,preview.count)
                assertEquals(0,preview.index)
                assertTrue(preview.bitmap.width>0 && preview.bitmap.height>0)
            }finally{preview.bitmap.recycle()}
        }finally{origin.close();restored.close();dir.deleteRecursively()}
    }
}
