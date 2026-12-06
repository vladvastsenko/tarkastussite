package fi.vladi.tarkastussite

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/** Called once at process startup, before any backup worker can create a staging file. */
internal object BackupScratch {
    // Match only the names produced by the backup subsystem, never broad cache contents.
    private val stage=Regex("site-(?:local-backup|local-restore|drive-backup|drive-restore|backup|restore)-[0-9]+")
    private val temp=Regex("site-(?:crypt|encrypted-import)-[0-9]+[.]tmp|site-verify-[0-9]+[.](?:zip|tsbackup)")
    private val legacy=Regex("(?:private|private-restore)-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]zip")
    private val pdfTemp=Regex("restore-[0-9]+[.]tmp")

    private fun remove(path:Path){
        // No FOLLOW_LINKS: even an unexpected symbolic link cannot lead outside the staging tree.
        Files.walkFileTree(path,object:SimpleFileVisitor<Path>(){
            override fun visitFile(file:Path,attrs:BasicFileAttributes):FileVisitResult{
                Files.deleteIfExists(file)
                return FileVisitResult.CONTINUE
            }
            override fun postVisitDirectory(dir:Path,exc:IOException?):FileVisitResult{
                if(exc!=null)throw exc
                Files.deleteIfExists(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }

    fun cleanup(cache:File,files:File):Boolean{
        var ok=true
        fun clean(root:File,pattern:(String)->Boolean){
            if(!root.exists())return
            if(!root.isDirectory || Files.isSymbolicLink(root.toPath())){ok=false;return}
            val entries=root.listFiles()
            if(entries==null){ok=false;return}
            for(entry in entries){
                if(!pattern(entry.name))continue
                if(runCatching{remove(entry.toPath())}.isFailure)ok=false
            }
        }
        clean(cache){stage.matches(it)||temp.matches(it)||legacy.matches(it)}
        // A crash between copying a PDF and renaming it may leave this exact temporary name.
        // Never remove content-addressed PDFs or any other persistent file.
        clean(File(files,"workspace-pdfs")){pdfTemp.matches(it)}
        return ok
    }
}
