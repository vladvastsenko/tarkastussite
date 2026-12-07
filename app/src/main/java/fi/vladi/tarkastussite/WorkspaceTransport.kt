package fi.vladi.tarkastussite

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.InputStream

/** Narrow, user-selected subtree only. No overwrite or delete operation. */
internal interface WorkspaceTransport {
    fun names(folder:String):List<String>
    fun directory(parent:String,name:String):String
    fun read(folder:String,name:String,limit:Int):ByteArray
    fun create(folder:String,name:String,mime:String,bytes:ByteArray)
    val root:String
}
internal interface PrivateBackupTransport:WorkspaceTransport {
    fun readFile(folder:String,name:String,target:java.io.File,limit:Long):Long
    fun createFile(folder:String,name:String,mime:String,source:java.io.File)
}
internal class SafWorkspace(private val resolver:ContentResolver,private val tree:Uri):PrivateBackupTransport {
    private data class Child(val id:String,val name:String,val mime:String)
    override val root=DocumentsContract.getTreeDocumentId(tree)
    private fun uri(id:String)=DocumentsContract.buildDocumentUriUsingTree(tree,id)
    private fun children(folder:String):List<Child> {
        val fields=arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE)
        val rows=mutableListOf<Child>()
        requireNotNull(resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,folder),fields,null,null,null)).use{c->
            while(c.moveToNext()){
                require(rows.size<10000)
                rows.add(Child(c.getString(0),c.getString(1),c.getString(2)))
            }
        }
        return rows
    }
    /** Read-only browser; identities come from live child listings, not file names or paths. */
    data class PdfItem(val id:String,val name:String,val folder:Boolean)
    private fun pdfDirectory(trail:List<PdfItem>):String {
        require(trail.size<=32)
        var folder=root
        val seen=mutableSetOf(root)
        for(item in trail) {
            require(item.folder && seen.add(item.id))
            folder=children(folder).single{it.id==item.id && it.mime==Document.MIME_TYPE_DIR}.id
        }
        return folder
    }
    private fun pdfItem(child:Child):PdfItem? {
        val dir=child.mime==Document.MIME_TYPE_DIR
        return if(dir || DrivePdfPreview.isPdf(child.name,child.mime)) PdfItem(child.id,child.name,dir) else null
    }
    fun pdfItems(trail:List<PdfItem>):List<PdfItem> = children(pdfDirectory(trail)).mapNotNull(::pdfItem)
        .filter { it.id!=root && trail.none{parent->parent.id==it.id} }
        .sortedWith(compareBy<PdfItem>{!it.folder}.thenBy{it.name.lowercase(java.util.Locale.ROOT)}.thenBy{it.id})
    fun openPdf(trail:List<PdfItem>,item:PdfItem):InputStream {
        require(!item.folder)
        val selected=pdfItems(trail).single{it.id==item.id && !it.folder}
        return requireNotNull(resolver.openInputStream(uri(selected.id)))
    }
    // Drive can contain unrelated duplicate names; only documents addressed by
    // this operation must be unique. Never pick an arbitrary duplicate.
    private fun child(folder:String,name:String):Child?{
        val matches=children(folder).filter{it.name==name}
        require(matches.size<=1){"Ambiguous provider name"}
        return matches.singleOrNull()
    }
    override fun names(folder:String)=children(folder).map{it.name}.distinct()
    override fun directory(parent:String,name:String):String {
        val old=child(parent,name)
        if(old!=null){require(old.mime==Document.MIME_TYPE_DIR);return old.id}
        val made=requireNotNull(DocumentsContract.createDocument(resolver,uri(parent),Document.MIME_TYPE_DIR,name))
        val id=DocumentsContract.getDocumentId(made)
        require(child(parent,name)?.id==id)
        return id
    }
    override fun read(folder:String,name:String,limit:Int):ByteArray {
        val child=requireNotNull(child(folder,name));require(child.mime!=Document.MIME_TYPE_DIR)
        return requireNotNull(resolver.openInputStream(uri(child.id))).use{bounded(it,limit)}
    }
    override fun create(folder:String,name:String,mime:String,bytes:ByteArray) {
        require(name !in names(folder))
        val made=requireNotNull(DocumentsContract.createDocument(resolver,uri(folder),mime,name))
        val id=DocumentsContract.getDocumentId(made)
        // Do not write to a provider-renamed file or an existing document.
        require(child(folder,name)?.id==id)
        requireNotNull(resolver.openOutputStream(made,"w")).use{it.write(bytes)}
        require(read(folder,name,bytes.size).contentEquals(bytes))
    }
    // Stream large private backup archives instead of allocating them on the heap.
    override fun readFile(folder:String,name:String,target:java.io.File,limit:Long):Long {
        require(limit>0)
        val child=requireNotNull(child(folder,name));require(child.mime!=Document.MIME_TYPE_DIR)
        try {
            var total=0L
            requireNotNull(resolver.openInputStream(uri(child.id))).use{input->
                target.outputStream().use{output->
                    val buffer=ByteArray(65536)
                    while(true){
                        val n=input.read(buffer);if(n<0)break
                        total+=n;require(total<=limit)
                        output.write(buffer,0,n)
                    }
                    output.fd.sync()
                }
            }
            return total
        }catch(e:Throwable){target.delete();throw e}
    }
    override fun createFile(folder:String,name:String,mime:String,source:java.io.File){
        require(source.isFile && source.length()>0 && name !in names(folder))
        val made=requireNotNull(DocumentsContract.createDocument(resolver,uri(folder),mime,name))
        val id=DocumentsContract.getDocumentId(made)
        require(child(folder,name)?.id==id)
        requireNotNull(resolver.openOutputStream(made,"w")).use{out->source.inputStream().use{it.copyTo(out,65536)}}
    }
    companion object {
        fun bounded(input:InputStream,limit:Int):ByteArray {
            val out=java.io.ByteArrayOutputStream()
            val b=ByteArray(8192)
            while(true){val n=input.read(b);if(n<0)break;require(out.size().toLong()+n<=limit);out.write(b,0,n)}
            return out.toByteArray()
        }
    }
}
