package fi.vladi.tarkastussite

import android.content.Intent
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile

/** Only a private, temporary preview copy. This does not save to a project or modify the provider. */
internal object DrivePdfPreview {
    const val REQUEST = 113
    private const val STALE_MILLIS=24L*60*60*1000
    private val cacheName=Regex("drive-preview-[0-9]+[.]pdf")
    fun pickerIntent()=Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        type="application/pdf"
        addCategory(Intent.CATEGORY_OPENABLE)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun isPdf(name:String,mime:String) = mime.equals("application/pdf",true) ||
        ((mime.isBlank() || mime=="application/octet-stream") && name.endsWith(".pdf",true))

    fun displayName(name:String):String = name.map {
        if(it.isISOControl() || Character.getType(it)==Character.FORMAT.toInt()) ' ' else it
    }.joinToString("").trim().take(200).ifBlank{"PDF"}

    internal fun cleanStale(cache:File,now:Long=System.currentTimeMillis()) {
        // This prefix is used only for imported temporary previews, never project or backup files.
        cache.listFiles()?.asSequence()?.filter { cacheName.matches(it.name) && it.isFile }
            ?.take(128)?.forEach { file ->
                val updated=file.lastModified()
                if(updated>0 && updated<now-STALE_MILLIS)file.delete()
            }
    }

    fun copy(cache:File,input:InputStream,limit:Int=WorkspaceDocuments.LIMIT):File {
        require(limit in 8..WorkspaceDocuments.LIMIT)
        cleanStale(cache)
        val target=File.createTempFile("drive-preview-",".pdf",cache)
        try {
            target.outputStream().use{output->
                var total=0L
                val buffer=ByteArray(65536)
                while(true) {
                    val count=input.read(buffer)
                    if(count<0)break
                    check(count>0)
                    total+=count
                    require(total<=limit)
                    output.write(buffer,0,count)
                }
            }
            checkComplete(target)
            WorkspaceLocalPdf.validate(target)
            return target
        } catch(e:Throwable) {
            target.delete()
            throw e
        }
    }
    // Reject malformed or interrupted transfers before invoking Android 8's native PDF parser.
    internal fun checkComplete(file:File) {
        RandomAccessFile(file,"r").use { input ->
            require(input.length() in 10..WorkspaceDocuments.LIMIT.toLong())
            val header=ByteArray(5);input.readFully(header)
            require(header.contentEquals("%PDF-".toByteArray(Charsets.US_ASCII)))
            val tail=ByteArray(minOf(input.length(),1024L).toInt())
            input.seek(input.length()-tail.size)
            input.readFully(tail)
            var end=tail.size
            while(end>0 && tail[end-1].toInt() in listOf(0,9,10,12,13,32))end--
            val footer="%%EOF".toByteArray(Charsets.US_ASCII)
            require(end>=footer.size && footer.indices.all{tail[end-footer.size+it]==footer[it]})
        }
    }
}
