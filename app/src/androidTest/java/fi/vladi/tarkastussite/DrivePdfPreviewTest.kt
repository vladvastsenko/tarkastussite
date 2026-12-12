package fi.vladi.tarkastussite

import android.content.Intent
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.DocumentsContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class DrivePdfPreviewTest {
    @Test fun pickerOnlyRequestsReadAndOrdinaryPdfUsesNativePreview() {
        val intent=DrivePdfPreview.pickerIntent()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,intent.action)
        assertEquals("application/pdf",intent.type)
        assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,intent.flags)
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir=kotlin.io.path.createTempDirectory(cache.toPath(),"drive-pdf-test-").toFile()
        try {
            val original=fixture()
            val preview=original.inputStream().use{DrivePdfPreview.copy(dir,it)}
            assertArrayEquals(original,preview.readBytes())
            val page=PdfPreviewPage.read(preview,1)
            assertEquals(2,page.count)
            assertEquals(1,page.index)
            page.bitmap.recycle()
            assertTrue(preview.delete())
            assertTrue(dir.listFiles().orEmpty().isEmpty())
        } finally {dir.deleteRecursively()}
    }

    @Test fun anAppGeneratedPdfCanBeSharedAsAnOrdinaryReadOnlyAttachment() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val original=fixture()
        val file=java.io.File(context.cacheDir,"diary-"+java.util.UUID.randomUUID()+".pdf").apply{writeBytes(original)}
        try{
            val share=CommonDrivePdf.shareIntent(context,file,"Test report.pdf")
            assertEquals(Intent.ACTION_SEND,share.action)
            assertEquals("application/pdf",share.type)
            assertEquals(0,share.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            assertTrue((share.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)
            val attachment=checkNotNull(share.clipData).getItemAt(0).uri
            assertArrayEquals(original,checkNotNull(context.contentResolver.openInputStream(attachment)).use{it.readBytes()})
            assertArrayEquals(original,file.readBytes())
        }finally{file.delete()}
    }

    @Test fun truncatedOversizedAndWrongFilesLeaveNoPreviewCopy() {
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir=kotlin.io.path.createTempDirectory(cache.toPath(),"drive-bad-pdf-").toFile()
        try {
            val original=fixture()
            for((bytes,limit) in listOf(
                original.copyOf(original.size/2) to WorkspaceDocuments.LIMIT,
                original to original.size-1,
                "This is not a PDF".toByteArray() to WorkspaceDocuments.LIMIT
            )) {
                assertTrue(runCatching{bytes.inputStream().use{DrivePdfPreview.copy(dir,it,limit)}}.isFailure)
                assertTrue(dir.listFiles().orEmpty().isEmpty())
            }
            // Bad inputs must not poison the subsequent native renderer.
            val preview=original.inputStream().use{DrivePdfPreview.copy(dir,it)}
            val page=PdfPreviewPage.read(preview,0)
            assertEquals(2,page.count)
            page.bitmap.recycle()
        } finally {dir.deleteRecursively()}
    }

    @Test fun ordinaryPreviewCanOpenOverFiftyMegabytesWithoutRaisingWorkspaceLimit() {
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir=kotlin.io.path.createTempDirectory(cache.toPath(),"drive-large-pdf-").toFile()
        try {
            val file=java.io.File(dir,"source.pdf")
            largePdf(file)
            assertTrue(file.length()>50L*1024*1024)
            assertEquals(16*1024*1024,WorkspaceDocuments.LIMIT)
            val copy=file.inputStream().use{DrivePdfPreview.copy(dir,it)}
            assertEquals(file.length(),copy.length())
            val page=PdfPreviewPage.read(copy,0)
            try { assertEquals(1,page.count) } finally { page.bitmap.recycle() }
        } finally {dir.deleteRecursively()}
    }

    @Test fun over64MiBUsesOnlyTheExactReadOnlyDocumentForKnownAndUnknownSizes() {
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir=kotlin.io.path.createTempDirectory(cache.toPath(),"drive-over-preview-limit-").toFile()
        try {
            val file=java.io.File(dir,"large-document.pdf")
            largePdf(file,payload=65*1024*1024)
            assertTrue(file.length()>DrivePdfPreview.LIMIT.toLong())
            val page=PdfPreviewPage.read(file,0)
            try { assertEquals(1,page.count) } finally { page.bitmap.recycle() }

            val tree=DocumentsContract.buildTreeDocumentUri("test.site.shared","folder")
            val document=DocumentsContract.buildDocumentUriUsingTree(tree,"exact PDF id")
            for(size in listOf(file.length(),null)) {
                val prepared=file.inputStream().use{DrivePdfPreview.prepare(dir,document,it,size){true}}
                assertEquals(DrivePdfPreview.Prepared.External(document),prepared)
                assertEquals(setOf("large-document.pdf"),dir.listFiles().orEmpty().map{it.name}.toSet())
                val firstOnly=DrivePdfPreview.viewerIntent((prepared as DrivePdfPreview.Prepared.External).uri)
                assertEquals(Intent.ACTION_VIEW,firstOnly.action)
                assertEquals("application/pdf",firstOnly.type)
                assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,firstOnly.flags)
                assertEquals(document,firstOnly.data)
                assertEquals(1,firstOnly.clipData!!.itemCount)
                assertEquals(document,firstOnly.clipData!!.getItemAt(0).uri)
                assertNotEquals(tree,firstOnly.data)
            }
        }finally{dir.deleteRecursively()}
    }

    @Test fun malformedOrCancelledInputDoesNotOpenElsewhereOrLeavePartialCache() {
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir=kotlin.io.path.createTempDirectory(cache.toPath(),"drive-cancel-test-").toFile()
        val document=Uri.parse("content://test.site.shared/document/pdf")
        try {
            assertTrue(runCatching {
                "not a pdf".byteInputStream().use {
                    DrivePdfPreview.prepare(dir,document,it,65L*1024*1024){true}
                }
            }.isFailure)
            var checks=0
            assertTrue(runCatching {
                fixture().inputStream().use { DrivePdfPreview.prepare(dir,document,it,null){++checks<7} }
            }.isFailure)
            assertTrue(checks>=7)
            assertTrue(dir.listFiles().orEmpty().isEmpty())
            assertEquals(16*1024*1024,WorkspaceDocuments.LIMIT)
        }finally{dir.deleteRecursively()}
    }

    private fun largePdf(file:java.io.File,payload:Int=51*1024*1024) {
        java.io.RandomAccessFile(file,"rw").use { out ->
            fun append(value:String) {out.write(value.toByteArray(Charsets.US_ASCII))}
            val offsets=mutableListOf<Long>()
            fun obj(value:String) {
                offsets.add(out.filePointer)
                append("${offsets.size} 0 obj\n$value\nendobj\n")
            }
            append("%PDF-1.4\n")
            obj("<< /Type /Catalog /Pages 2 0 R >>")
            obj("<< /Type /Pages /Count 1 /Kids [3 0 R] >>")
            obj("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 500] /Contents 4 0 R >>")
            obj("<< /Length 0 >>\nstream\nendstream")
            // Unreferenced, bounded stream makes the file large without burdening page rendering.
            offsets.add(out.filePointer)
            append("5 0 obj\n<< /Length $payload >>\nstream\n")
            out.seek(out.filePointer+payload)
            append("\nendstream\nendobj\n")
            val xref=out.filePointer
            append("xref\n0 6\n0000000000 65535 f \n")
            offsets.forEach{append(it.toString().padStart(10,'0')+" 00000 n \n")}
            append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        }
    }

    private fun fixture():ByteArray {
        val document=PdfDocument()
        try {
            for(n in 1..2) {
                val page=document.startPage(PdfDocument.PageInfo.Builder(210,297,n).create())
                page.canvas.drawColor(if(n==1)Color.WHITE else Color.LTGRAY)
                document.finishPage(page)
            }
            return ByteArrayOutputStream().use{document.writeTo(it);it.toByteArray()}
        } finally {document.close()}
    }
}
