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
    fun existingDirectory(parent:String,name:String):String? = if(name in names(parent)) directory(parent,name) else null
    fun read(folder:String,name:String,limit:Int):ByteArray
    fun create(folder:String,name:String,mime:String,bytes:ByteArray)
    val root:String
}
internal interface PrivateBackupTransport:WorkspaceTransport {
    fun readFile(folder:String,name:String,target:java.io.File,limit:Long):Long
    fun createFile(folder:String,name:String,mime:String,source:java.io.File)
}
internal data class WorkspaceChild(val id:String,val name:String,val mime:String)

/** Newly created documents remain addressable while a provider's child list catches up. */
internal class WorkspaceChildIndex {
    private val justCreated=mutableMapOf<Pair<String,String>,WorkspaceChild>()
    fun find(folder:String,name:String,listed:List<WorkspaceChild>):WorkspaceChild? {
        val matches=listed.filter{it.name==name}
        require(matches.size<=1){"Ambiguous provider name"}
        val created=justCreated[folder to name]
        val entry=matches.singleOrNull()
        require(created==null || entry==null || entry.id==created.id){"Ambiguous provider name"}
        return entry ?: created
    }
    fun remember(folder:String,id:String,name:String,mime:String,direct:WorkspaceChild){
        require(direct.id==id && direct.name==name && direct.mime==mime)
        justCreated[folder to name]=direct
    }
    fun names(folder:String,listed:List<WorkspaceChild>)=
        (listed.map{it.name}+justCreated.keys.filter{it.first==folder}.map{it.second}).distinct()
}

internal class SafWorkspace(private val resolver:ContentResolver,private val tree:Uri):PrivateBackupTransport {
    override val root=DocumentsContract.getTreeDocumentId(tree)
    private fun uri(id:String)=DocumentsContract.buildDocumentUriUsingTree(tree,id)
    private fun children(folder:String,preview:Boolean=false):List<WorkspaceChild> {
        val fields=arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE)
        val rows=mutableListOf<WorkspaceChild>()
        requireNotNull(resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,folder),fields,null,null,null)).use{c->
            while(c.moveToNext()){
                require(rows.size<10000)
                val id=c.getString(0).orEmpty()
                val name=c.getString(1).orEmpty()
                val mime=c.getString(2).orEmpty()
                if(!preview)require(id.isNotBlank() && name.isNotBlank()){"Incomplete provider entry"}
                rows.add(WorkspaceChild(id,name,mime))
            }
        }
        return rows
    }
    private fun previewChildren(folder:String):List<WorkspaceChild> {
        val listed=children(folder,preview=true)
        require(listed.none{it.name==WorkspaceProtocol.PRIVATE_MARKER}){"Private backup folder"}
        return listed.filter{it.id.isNotBlank() && it.name.isNotBlank()}
    }
    /** Read-only browser; identities come from live child listings, not file names or paths. */
    data class PdfItem(val id:String,val name:String,val folder:Boolean)
    private fun visiblePdfFolder(trail:List<PdfItem>,name:String):Boolean {
        // App-owned object folders can legitimately start with "_" or end with "_sync".
        if(trail.size==1 && trail.first().name==CommonDrivePdf.FOLDER && " — " in name)return true
        if(trail.lastOrNull()?.name==CommonDrivePdf.LEGACY_SITE_FOLDER)return name=="Projects"
        return !CommonDrivePdf.technicalFolder(name)
    }

    private fun pdfDirectory(trail:List<PdfItem>):String {
        require(trail.size<=32)
        var folder=root
        val seen=mutableSetOf(root)
        for((depth,item) in trail.withIndex()) {
            require(item.folder && seen.add(item.id))
            val child=previewChildren(folder).single{it.id==item.id && it.mime==Document.MIME_TYPE_DIR}
            require(child.name==item.name && visiblePdfFolder(trail.take(depth),child.name))
            folder=child.id
        }
        return folder
    }
    private fun pdfItem(child:WorkspaceChild):PdfItem? {
        val dir=child.mime==Document.MIME_TYPE_DIR
        return if(dir || (!CommonDrivePdf.temporaryPdf(child.name) && DrivePdfPreview.isPdf(child.name,child.mime)))
            PdfItem(child.id,child.name,dir) else null
    }
    fun pdfItems(trail:List<PdfItem>):List<PdfItem> = previewChildren(pdfDirectory(trail)).mapNotNull(::pdfItem)
        .filter{if(it.folder)visiblePdfFolder(trail,it.name) else trail.lastOrNull()?.name!=CommonDrivePdf.LEGACY_SITE_FOLDER}
        .filter { it.id!=root && trail.none{parent->parent.id==it.id} }
        .sortedWith(compareBy<PdfItem>{!it.folder}.thenBy{it.name.lowercase(java.util.Locale.ROOT)}.thenBy{it.id})
    fun pdfDocumentUri(trail:List<PdfItem>,item:PdfItem):Uri {
        require(!item.folder)
        val selected=pdfItems(trail).single{it.id==item.id && !it.folder}
        return uri(selected.id)
    }
    fun openPdf(trail:List<PdfItem>,item:PdfItem):InputStream =
        requireNotNull(resolver.openInputStream(pdfDocumentUri(trail,item)))
    // Drive can contain unrelated duplicate names; only documents addressed by
    // this operation must be unique. Never pick an arbitrary duplicate.
    // A provider can return the created document before its parent listing catches up.
    // Remember it only inside this operation, after verifying the exact provider ID and name.
    private val index=WorkspaceChildIndex()
    private fun child(folder:String,name:String)=index.find(folder,name,children(folder))
    private fun commonChildren(folder:String,target:String):List<WorkspaceChild> =
        children(folder,preview=true).also{listed->
            require(listed.none{it.name==WorkspaceProtocol.PRIVATE_MARKER}){"Private backup folder"}
            require(listed.none{it.name==target && it.id.isBlank()}){"Incomplete destination"}
        }.filter{it.id.isNotBlank() && it.name.isNotBlank()}

    private fun createExact(folder:String,name:String,mime:String,relaxed:Boolean=false):Uri {
        fun listing()=if(relaxed)commonChildren(folder,name) else children(folder)
        val before=listing()
        require(index.find(folder,name,before)==null)
        val made=requireNotNull(DocumentsContract.createDocument(resolver,uri(folder),mime,name))
        require(made.authority==tree.authority)
        val id=DocumentsContract.getDocumentId(made)
        require(id!=folder && id!=root && before.none{it.id==id}){"Provider aliased a document"}
        val columns=arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE)
        val direct=requireNotNull(resolver.query(uri(id),columns,null,null,null)).use{c->
            require(c.moveToFirst())
            WorkspaceChild(c.getString(0),c.getString(1),c.getString(2)).also{require(!c.moveToNext())}
        }
        // Never open a renamed or aliased document for writing.
        index.remember(folder,id,name,mime,direct)
        // Reject a concurrent duplicate if visible, without requiring the new child to be listed.
        index.find(folder,name,listing())
        return uri(id)
    }
    /** Plain interchange never asks WorkspaceProtocol to initialize the selected tree. */
    @Synchronized fun publishCommonPdf(source:java.io.File,name:String,pair:CommonDrivePdf.ReportPair?=null,allowed:()->Boolean) {
        check(allowed())
        DrivePdfPreview.checkComplete(source)
        require(CommonDrivePdf.validName(name))
        fun directory(parent:String,title:String):String {
            val existing=index.find(parent,title,commonChildren(parent,title))
            check(allowed())
            return existing?.also{require(it.mime==Document.MIME_TYPE_DIR && it.id!=root && it.id!=parent)}?.id
                ?: DocumentsContract.getDocumentId(createExact(parent,title,Document.MIME_TYPE_DIR,relaxed=true))
        }
        val shared=directory(root,CommonDrivePdf.FOLDER)
        check(allowed())
        val folder=pair?.folder?.let{directory(shared,it)} ?: shared
        check(allowed())
        val made=createExact(folder,name,"application/pdf",relaxed=true)
        try {
            check(allowed())
            requireNotNull(resolver.openOutputStream(made,"w")).use{out->source.inputStream().use{it.copyTo(out,65536)}}
            check(allowed())
            val digest=requireNotNull(resolver.openInputStream(made)).use{DiaryPhotoCodec.digest(it)}
            check(digest==source.inputStream().use{DiaryPhotoCodec.digest(it)})
        }catch(e:Exception){
            if(allowed())runCatching{DocumentsContract.deleteDocument(resolver,made)}
            throw e
        }
    }
    /** Explicit single-PDF save into the exact shared folder already selected by the user. */
    @Synchronized fun savePdfInSharedRoot(source:java.io.File,name:String,allowed:()->Boolean) {
        check(allowed())
        DrivePdfPreview.checkComplete(source)
        require(SiteExportName.validSharedPdfName(name))
        val expected=source.inputStream().use{DiaryPhotoCodec.digest(it)}
        check(allowed())
        val childNames = commonChildren(root, name).map { it.name.lowercase(java.util.Locale.ROOT) }.toSet()
        val destination = SiteExportName.availablePdfName(name) { it.lowercase(java.util.Locale.ROOT) in childNames }
        check(allowed())
        val made=createExact(root,destination,"application/pdf",relaxed=true)
        try {
            check(allowed())
            requireNotNull(resolver.openOutputStream(made,"w")).use{out->
                source.inputStream().use{input->
                    val buffer=ByteArray(65536)
                    while(true){
                        check(allowed())
                        val count=input.read(buffer)
                        if(count<0)break
                        out.write(buffer,0,count)
                    }
                }
            }
            check(allowed())
            val verified=requireNotNull(resolver.openInputStream(made)).use{DiaryPhotoCodec.digest(it)}
            check(verified==expected && allowed())
        }catch(e:Exception){
            if(allowed())runCatching{DocumentsContract.deleteDocument(resolver,made)}
            throw e
        }
    }

    override fun names(folder:String)=index.names(folder,children(folder))
    override fun existingDirectory(parent:String,name:String):String? = child(parent,name)?.let {
        require(it.mime==Document.MIME_TYPE_DIR)
        it.id
    }
    override fun directory(parent:String,name:String):String {
        val old=child(parent,name)
        if(old!=null){require(old.mime==Document.MIME_TYPE_DIR);return old.id}
        return DocumentsContract.getDocumentId(createExact(parent,name,Document.MIME_TYPE_DIR))
    }
    override fun read(folder:String,name:String,limit:Int):ByteArray {
        val child=requireNotNull(child(folder,name));require(child.mime!=Document.MIME_TYPE_DIR)
        return requireNotNull(resolver.openInputStream(uri(child.id))).use{bounded(it,limit)}
    }
    override fun create(folder:String,name:String,mime:String,bytes:ByteArray) {
        val made=createExact(folder,name,mime)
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
        require(source.isFile && source.length()>0)
        val made=createExact(folder,name,mime)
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