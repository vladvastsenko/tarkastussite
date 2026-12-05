package fi.vladi.tarkastussite

import java.io.File
import android.util.AtomicFile
import java.util.UUID

/** Activity recreation only; never writes unfinished marks into report data. */
internal object PhotoDraft {
    private val pattern=Regex("markup-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]json")
    fun newName()="markup-"+UUID.randomUUID()+".json"
    private fun file(dir:File,name:String):AtomicFile {
        require(pattern.matches(name));return AtomicFile(File(dir,name))
    }
    fun write(dir:File,name:String,rows:List<PhotoMarks.Mark>){
        val bytes=PhotoMarks.encode(rows).toByteArray(Charsets.UTF_8)
        val f=file(dir,name);val stream=f.startWrite()
        try{stream.write(bytes);f.finishWrite(stream)}catch(e:Throwable){f.failWrite(stream);throw e}
    }
    fun read(dir:File,name:String):List<PhotoMarks.Mark>{
        val bytes=file(dir,name).openRead().use{SafWorkspace.bounded(it,900000)}
        return PhotoMarks.decode(bytes.toString(Charsets.UTF_8))
    }
    fun delete(dir:File,name:String){if(pattern.matches(name))file(dir,name).delete()}
}
