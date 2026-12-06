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
internal class SafWorkspace(private val resolver:ContentResolver,private val tree:Uri):WorkspaceTransport {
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
        require(rows.map{it.name}.distinct().size==rows.size){"Ambiguous provider names"}
        return rows
    }
    override fun names(folder:String)=children(folder).map{it.name}
    override fun directory(parent:String,name:String):String {
        val old=children(parent).singleOrNull{it.name==name}
        if(old!=null){require(old.mime==Document.MIME_TYPE_DIR);return old.id}
        val made=requireNotNull(DocumentsContract.createDocument(resolver,uri(parent),Document.MIME_TYPE_DIR,name))
        val id=DocumentsContract.getDocumentId(made)
        require(children(parent).singleOrNull{it.name==name}?.id==id)
        return id
    }
    override fun read(folder:String,name:String,limit:Int):ByteArray {
        val child=children(folder).single{it.name==name};require(child.mime!=Document.MIME_TYPE_DIR)
        return requireNotNull(resolver.openInputStream(uri(child.id))).use{bounded(it,limit)}
    }
    override fun create(folder:String,name:String,mime:String,bytes:ByteArray) {
        require(name !in names(folder))
        val made=requireNotNull(DocumentsContract.createDocument(resolver,uri(folder),mime,name))
        val id=DocumentsContract.getDocumentId(made)
        // Do not write to a provider-renamed file or an existing document.
        require(children(folder).singleOrNull{it.name==name}?.id==id)
        requireNotNull(resolver.openOutputStream(made,"w")).use{it.write(bytes)}
        require(read(folder,name,bytes.size).contentEquals(bytes))
    }
    // Stream large private backup archives instead of allocating them on the heap.
    fun readFile(folder:String,name:String,target:java.io.File,limit:Long):Long {
        require(limit>0)
        val child=children(folder).single{it.name==name};require(child.mime!=Document.MIME_TYPE_DIR)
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
    fun createFile(folder:String,name:String,mime:String,source:java.io.File){
        require(source.isFile && source.length()>0 && name !in names(folder))
        val made=requireNotNull(DocumentsContract.createDocument(resolver,uri(folder),mime,name))
        val id=DocumentsContract.getDocumentId(made)
        require(children(folder).singleOrNull{it.name==name}?.id==id)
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
