package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class DrivePdfRulesTest {
    @Test fun everyActiveLocaleHasReadableActions() {
        assertTrue(DrivePdfLabels.complete())
        assertEquals("Открыть PDF с Google Drive",DrivePdfLabels.get("ru").open)
    }
    @Test fun detectsPlainPdfsButNotDescriptorsOrPhotos() {
        assertTrue(DrivePdfPreview.isPdf("any","application/pdf"))
        assertTrue(DrivePdfPreview.isPdf("Cloud.Pdf","application/octet-stream"))
        assertFalse(DrivePdfPreview.isPdf("file.pdf.json","application/json"))
        assertFalse(DrivePdfPreview.isPdf("photo.pdf","image/jpeg"))
        assertEquals("two  versions.pdf",DrivePdfPreview.displayName("two\u202e\nversions.pdf"))
    }
    @Test fun cleanupOnlyRemovesAgedTemporaryPreviewFiles() {
        val dir=kotlin.io.path.createTempDirectory("preview-cleanup-").toFile()
        val now=System.currentTimeMillis()
        try {
            val old=File(dir,"drive-preview-1234.pdf").apply { writeText("old");assertTrue(setLastModified(now-90_000_000L)) }
            val fresh=File(dir,"drive-preview-1235.pdf").apply { writeText("fresh") }
            val original=File(dir,"report.pdf").apply { writeText("keep");assertTrue(setLastModified(now-90_000_000L)) }
            val invalid=File(dir,"drive-preview-not-a-temp.pdf").apply { writeText("keep");assertTrue(setLastModified(now-90_000_000L)) }
            DrivePdfPreview.cleanStale(dir,now)
            assertFalse(old.exists())
            assertTrue(fresh.exists() && original.exists() && invalid.exists())
        } finally {dir.deleteRecursively()}
    }
    @Test fun checksEnvelopeBeforeNativeParser() {
        val file=File.createTempFile("pdf-envelope-",".pdf")
        try {
            file.writeText("%PDF-1.7\n...\n%%EOF\r\n")
            DrivePdfPreview.checkComplete(file)
            for(bad in listOf("%PDF-1.7\n...","garbage\n%%EOF","%PDF-1.7\n%%EOF\nnot complete")) {
                file.writeText(bad)
                assertTrue(runCatching{DrivePdfPreview.checkComplete(file)}.isFailure)
            }
        }finally{file.delete()}
    }
}
