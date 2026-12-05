package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import fi.vladi.tarkastussite.tep.Tep
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.RandomAccessFile

/** Private content-addressed PDF cache. Metadata is written only after verified file persistence. */
internal object WorkspaceLocalPdf {
    private fun path(root:File,hash:String):File {
        require(hash.matches(Regex("[0-9a-f]{64}")))
        val dir=File(root,"workspace-pdfs");require(dir.isDirectory || dir.mkdirs())
        return File(dir,hash+".pdf")
    }
    fun verified(root:File,doc:WorkspaceDocument):File {
        val f=path(root,doc.sha256)
        require(f.isFile && f.length()==doc.bytes.toLong() && f.inputStream().use{DiaryPhotoCodec.digest(it)}==doc.sha256)
        return f
    }
    // Android 8 can leave PDFium in an error state after its constructor opens
    // an obviously truncated file. Reject incomplete transfers before native parsing.
    private fun requirePdfEnd(f:File) {
        RandomAccessFile(f,"r").use{input->
            val n=minOf(input.length(),1024L).toInt()
            require(n>=5)
            val tail=ByteArray(n)
            input.seek(input.length()-n)
            input.readFully(tail)
            var end=tail.size
            while(end>0 && tail[end-1].toInt() in listOf(0,9,10,12,13,32))end--
            val footer="%%EOF".toByteArray(Charsets.US_ASCII)
            require(end>=footer.size && footer.indices.all{tail[end-footer.size+it]==footer[it]})
        }
    }

    fun validate(f:File) {
        requirePdfEnd(f)
        val descriptor=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer=try{PdfRenderer(descriptor)}catch(e:Exception){descriptor.close();throw e}
        renderer.use{require(it.pageCount in 1..2000)}
    }
    fun save(root:File,dao:SiteDao,doc:WorkspaceDocument,bytes:ByteArray) {
        WorkspaceDocuments.checkPdf(bytes);require(bytes.size==doc.bytes && Tep.sha256(bytes)==doc.sha256)
        val old=dao.workspaceDocument(doc.id)
        require(old==null || old.descriptorHash==doc.descriptorHash)
        val f=path(root,doc.sha256)
        if(f.exists())verified(root,doc)
        else {
            val temp=File.createTempFile("pdf-",".tmp",f.parentFile)
            try {
                temp.outputStream().use{it.write(bytes);it.fd.sync()}
                validate(temp)
                check(temp.renameTo(f) || (f.isFile && verified(root,doc)==f))
            } finally {temp.delete()}
        }
        verified(root,doc)
        if(old==null)dao.insertWorkspaceDocument(doc)
    }
}
