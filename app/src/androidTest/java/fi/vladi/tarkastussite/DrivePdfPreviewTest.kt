package fi.vladi.tarkastussite

import android.content.Intent
import android.graphics.Color
import android.graphics.pdf.PdfDocument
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
