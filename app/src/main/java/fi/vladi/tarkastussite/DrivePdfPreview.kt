package fi.vladi.tarkastussite

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile

/** Only a private, temporary preview copy. This does not save to a project or modify the provider. */
internal object DrivePdfPreview {
    const val REQUEST = 113
    const val LIMIT = 64 * 1024 * 1024
    private val MAGIC="%PDF-".toByteArray(Charsets.US_ASCII)
    private const val CACHE_RESERVE = 8L * 1024 * 1024
    private class ExternalPreviewRequired : IOException()
    sealed interface Prepared {
        data class InApp(val file: File):Prepared
        data class External(val uri: Uri):Prepared
    }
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

    fun viewerIntent(uri:Uri):Intent {
        require(uri.scheme=="content" && !uri.authority.isNullOrBlank())
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/pdf").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData=ClipData.newRawUri("PDF",uri)
        }
    }

    /** Preview only: larger documents stay at their provider. Never grant the containing tree. */
    fun prepare(cache:File,uri:Uri,input:InputStream,knownLength:Long?,authorized:()->Boolean):Prepared {
        require(uri.scheme=="content" && !uri.authority.isNullOrBlank())
        val source=BufferedInputStream(input)
        check(authorized())
        source.mark(MAGIC.size)
        val header=ByteArray(MAGIC.size)
        var filled=0
        while(filled<header.size) {
            check(authorized())
            val read=source.read(header,filled,header.size-filled)
            require(read>0)
            filled+=read
        }
        require(header.contentEquals(MAGIC))
        source.reset()
        check(authorized())
        if(knownLength!=null && knownLength>LIMIT)return Prepared.External(uri)
        return try{
            Prepared.InApp(copy(cache,source,authorized=authorized))
        }catch(e:ExternalPreviewRequired){
            check(authorized())
            Prepared.External(uri)
        }
    }

    fun copy(cache:File,input:InputStream,limit:Int=LIMIT,authorized:()->Boolean={true}):File {
        require(limit in 8..LIMIT)
        check(authorized())
        cleanStale(cache)
        val target=File.createTempFile("drive-preview-",".pdf",cache)
        try {
            target.outputStream().use{output->
                var total=0L
                val buffer=ByteArray(65536)
                while(true) {
                    check(authorized())
                    val count=input.read(buffer)
                    if(count<0)break
                    check(count>0)
                    total+=count
                    if(total>limit || cache.usableSpace<CACHE_RESERVE+count)throw ExternalPreviewRequired()
                    check(authorized())
                    output.write(buffer,0,count)
                }
            }
            check(authorized())
            checkComplete(target)
            WorkspaceLocalPdf.validate(target)
            check(authorized())
            return target
        } catch(e:Throwable) {
            target.delete()
            throw e
        }
    }
    // Reject malformed or interrupted transfers before invoking Android 8's native PDF parser.
    internal fun checkComplete(file:File) {
        RandomAccessFile(file,"r").use { input ->
            require(input.length() in 10..LIMIT.toLong())
            val header=ByteArray(5);input.readFully(header)
            require(header.contentEquals(MAGIC))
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
