package fi.vladi.tarkastussite

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class BackupScratchTest {
    @Test fun onlyInterruptedBackupFilesAreRemoved(){
        val root=kotlin.io.path.createTempDirectory("scratch-test-").toFile()
        try{
            val cache=File(root,"cache").apply{mkdir()}
            val files=File(root,"files").apply{mkdir()}
            val pdfs=File(files,"workspace-pdfs").apply{mkdir()}
            val stages=listOf("site-local-backup-123","site-local-restore-234","site-drive-backup-345","site-drive-restore-456","site-backup-567","site-restore-678").map{
                File(cache,it).apply{mkdir();File(this,"data.zip").writeText("private")}
            }
            val temporary=listOf("site-crypt-123.tmp","site-encrypted-import-456.tmp","site-verify-234.tsbackup","site-verify-345.zip","private-12345678-1234-1234-1234-123456789abc.zip","private-restore-12345678-1234-1234-1234-123456789abc.zip").map{
                File(cache,it).apply{writeText("temporary")}
            }
            val partialPdf=File(pdfs,"restore-123.tmp").apply{writeText("partial")}
            val preserved=listOf(File(cache,"backup-12345678-1234-1234-1234-123456789abc.tsbackup"),
                File(cache,"diary-123.pdf"),File(cache,"site-backup-not-ours"),File(pdfs,"a".repeat(64)+".pdf"),
                File(files,"site.db")).onEach{it.writeText("preserve")}
            assertTrue(BackupScratch.cleanup(cache,files))
            assertTrue((stages+temporary+partialPdf).none{it.exists()})
            assertTrue(preserved.all{it.readText()=="preserve"})
            assertTrue(BackupScratch.cleanup(cache,files))
        }finally{root.deleteRecursively()}
    }

    @Test fun doesNotFollowSymbolicLinks(){
        val root=kotlin.io.path.createTempDirectory("scratch-link-").toFile()
        try{
            val cache=File(root,"cache").apply{mkdir()}
            val files=File(root,"files").apply{mkdir()}
            val keep=File(files,"keep.txt").apply{writeText("keep")}
            val link=File(cache,"site-restore-123")
            Files.createSymbolicLink(link.toPath(),files.toPath())
            assertTrue(BackupScratch.cleanup(cache,files))
            assertFalse(Files.isSymbolicLink(link.toPath()))
            assertEquals("keep",keep.readText())
        }finally{root.deleteRecursively()}
    }
}
