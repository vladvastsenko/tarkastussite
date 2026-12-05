package fi.vladi.tarkastussite

import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Test

class BundleArchiveTest {
    @Test fun archiveAndManifest() {
        val dir=kotlin.io.path.createTempDirectory().toFile()
        try {
            val output=File(dir,"test.zip")
            BundleArchive.write(output,listOf("001-offer.pdf" to {f:File->f.writeText("one")})){f,entries->
                assertEquals(1,entries.size)
                assertEquals("7692c3ad3540bb803c020b3aee66cd8887123234ea0c6e7143c0add73ff431ed",entries[0].sha256)
                f.writeText("index")
            }
            ZipFile(output).use{zip->
                assertNotNull(zip.getEntry("00-index.pdf"))
                assertEquals("one",zip.getInputStream(zip.getEntry("001-offer.pdf")).bufferedReader().use{it.readText()})
                assertTrue(zip.getInputStream(zip.getEntry("SHA256SUMS.txt")).bufferedReader().use{it.readText()}.contains("001-offer.pdf"))
            }
        } finally {dir.deleteRecursively()}
    }
    @Test fun failureLeavesNoArchive() {
        val dir=kotlin.io.path.createTempDirectory().toFile()
        try {
            val output=File(dir,"test.zip")
            assertTrue(runCatching{BundleArchive.write(output,listOf("001-offer.pdf" to {_:File->error("failed")})){_,_->}}.isFailure)
            assertFalse(output.exists())
            assertEquals(0,dir.listFiles()?.size)
        } finally {dir.deleteRecursively()}
    }
}
