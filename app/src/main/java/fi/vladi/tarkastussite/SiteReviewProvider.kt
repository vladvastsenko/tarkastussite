package fi.vladi.tarkastussite

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.File
import java.util.UUID

/** Non-exported, no grants, no roots visible to the system picker. IDs are in-memory demo rows only. */
class SiteReviewProvider : ContentProvider() {
    private data class Row(val id:String,val name:String,val mime:String,val parent:String?)
    private class Tree(val directory:File,id:String) {
        val rows=linkedMapOf(id to Row(id,"review",Document.MIME_TYPE_DIR,null))
        fun file(row:Row)=File(directory,row.id)
    }

    companion object {
        private val trees=mutableMapOf<String,Tree>()
        internal fun createTree(ctx:Context,directory:File):Uri = synchronized(trees) {
            check(directory.mkdir())
            val id=UUID.randomUUID().toString()
            trees[id]=Tree(directory,id)
            DocumentsContract.buildTreeDocumentUri(ctx.packageName+".review",id)
        }
        internal fun removeTree(uri:Uri) = synchronized(trees) { trees.remove(DocumentsContract.getTreeDocumentId(uri));Unit }
    }

    private fun <T> read(uri:Uri,action:(Tree,Row)->T):T = synchronized(trees) {
        val tree=trees.getValue(DocumentsContract.getTreeDocumentId(uri))
        action(tree,tree.rows.getValue(DocumentsContract.getDocumentId(uri)))
    }

    override fun onCreate()=true
    override fun getType(uri:Uri)=read(uri){_,row->row.mime}
    override fun insert(uri:Uri,values:ContentValues?):Uri?=null
    override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=0
    override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=0

    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor =
        read(uri){tree,row->
            val cols=projection ?: arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE)
            val rows=if(uri.lastPathSegment=="children")tree.rows.values.filter{it.parent==row.id} else listOf(row)
            MatrixCursor(cols).apply {
                for(item in rows)addRow(cols.map{col->when(col){
                    Document.COLUMN_DOCUMENT_ID->item.id
                    Document.COLUMN_DISPLAY_NAME->item.name
                    Document.COLUMN_MIME_TYPE->item.mime
                    Document.COLUMN_SIZE->tree.file(item).length()
                    Document.COLUMN_FLAGS->if(item.mime==Document.MIME_TYPE_DIR)Document.FLAG_DIR_SUPPORTS_CREATE else Document.FLAG_SUPPORTS_WRITE
                    else->null
                }})
            }
        }

    @Suppress("DEPRECATION")
    override fun call(method:String,arg:String?,extras:Bundle?):Bundle? {
        val request=requireNotNull(extras)
        val uri=requireNotNull(request.getParcelable<Uri>("uri"))
        return read(uri){tree,row->when(method){
            "android:createDocument"->{
                require(row.mime==Document.MIME_TYPE_DIR && tree.rows.size<100)
                val name=requireNotNull(request.getString(Document.COLUMN_DISPLAY_NAME))
                val mime=requireNotNull(request.getString(Document.COLUMN_MIME_TYPE))
                require(name.length in 1..240 && tree.rows.values.none{it.parent==row.id && it.name==name})
                val new=Row(UUID.randomUUID().toString(),name,mime,row.id)
                tree.rows[new.id]=new
                Bundle().apply{putParcelable("uri",DocumentsContract.buildDocumentUriUsingTree(uri,new.id))}
            }
            "android:deleteDocument"->{
                require(row.parent!=null && tree.rows.values.none{it.parent==row.id})
                tree.rows.remove(row.id)
                tree.file(row).delete()
                Bundle()
            }
            else->null
        }}
    }

    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor = read(uri){tree,row->
        require(row.mime!=Document.MIME_TYPE_DIR)
        require(mode in setOf("r","w","wt","rw","rwt"))
        ParcelFileDescriptor.open(tree.file(row),ParcelFileDescriptor.parseMode(mode))
    }
}
