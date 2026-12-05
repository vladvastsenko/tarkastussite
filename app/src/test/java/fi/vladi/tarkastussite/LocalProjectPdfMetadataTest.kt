package fi.vladi.tarkastussite

import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class LocalProjectPdfMetadataTest {
    @Test fun identityUsesProjectAndBytesNotFilename(){
        val bytes="%PDF-1.6 hello".toByteArray()
        val project=UUID.randomUUID().toString()
        val first=LocalProjectPdf.meta(project,"report.pdf",bytes)
        val replay=LocalProjectPdf.meta(project,"renamed.pdf",bytes)
        val other=LocalProjectPdf.meta(UUID.randomUUID().toString(),null,bytes)
        val edited=LocalProjectPdf.meta(project,"report.pdf","%PDF-1.6 different".toByteArray())
        assertEquals(first.id,replay.id)
        assertEquals(first.sha256,other.sha256)
        assertNotEquals(first.id,other.id)
        assertNotEquals(first.id,edited.id)
        assertEquals("PDF",other.title)
        assertEquals("Document Name.pdf",LocalProjectPdf.meta(project,"Document\nName.pdf",bytes).title)
        assertTrue(runCatching{LocalProjectPdf.meta(project,null,"not PDF content".toByteArray())}.isFailure)
        assertTrue(runCatching{LocalProjectPdf.meta(project,null,ByteArray(WorkspaceDocuments.LIMIT+1))}.isFailure)
    }

    @Test fun importActionHasEveryActiveLanguage(){
        val default=LocalProjectPdf.importLabel("en")
        for (locale in Labels.names.keys) {
            assertTrue(LocalProjectPdf.importLabel(locale).isNotBlank())
            if(locale!="en")assertNotEquals(default,LocalProjectPdf.importLabel(locale))
        }
    }
}
