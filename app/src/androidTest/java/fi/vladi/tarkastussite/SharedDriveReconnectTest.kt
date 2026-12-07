package fi.vladi.tarkastussite

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedDriveReconnectTest {
    private val tree=DocumentsContract.buildTreeDocumentUri("test.site.documents","existing-site-folder")

    @Test fun acquirePermissionAgainAfterAppStateIsGone(){
        var persisted=false
        var acquireCount=0
        fun connect()=WorkspaceAccess.keepSharedTree(tree,null,{uri,flags->
            assertEquals(tree,uri)
            assertEquals(WorkspaceAccess.GRANT,flags)
            acquireCount++
            persisted=true
        },{persisted})
        connect()
        connect()
        assertEquals(1,acquireCount)
        persisted=false // Android grants and app preferences are removed on reinstall.
        connect()
        assertEquals(2,acquireCount)
        assertThrows(IllegalArgumentException::class.java){
            WorkspaceAccess.keepSharedTree(tree,tree.toString(),{_,_->fail("Must not acquire a private backup tree")},{true})
        }
        assertThrows(IllegalStateException::class.java){
            WorkspaceAccess.keepSharedTree(tree,null,{_,_->Unit},{false})
        }
    }

    @Test @SdkSuppress(minSdkVersion=29)
    fun nonemptyFolderWithDelayedChildListingCanBeSelectedAgain(){
        val provider=FolderProvider()
        val remote=SafWorkspace(ContentResolver.wrap(provider),tree)
        var persisted=false
        fun connect()=WorkspaceAccess.keepSharedTree(tree,null,{_,_->persisted=true},{persisted})
        connect()
        persisted=false
        provider.failList=true
        assertThrows(IllegalStateException::class.java){WorkspaceProtocol.validateSelection(remote)}
        val before=provider.queries
        connect()
        assertEquals("Selection must not ask Drive to enumerate its child files",before,provider.queries)
        provider.failList=false
        assertEquals(listOf("Existing.pdf"),remote.pdfItems(emptyList()).map{it.name})
        // An incomplete row may not silently turn a real private folder into a team PDF folder.
        provider.privateMarker=true
        assertThrows(IllegalArgumentException::class.java){remote.pdfItems(emptyList())}
    }

    private class FolderProvider:ContentProvider() {
        var failList=false
        var privateMarker=false
        var queries=0
        override fun onCreate()=true
        override fun getType(uri:Uri):String?=null
        override fun insert(uri:Uri,values:ContentValues?):Uri?=error("Unexpected provider write")
        override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=error("Unexpected provider write")
        override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=error("Unexpected provider write")
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor {
            queries++
            check(!failList){"Provider's child listing is not ready yet"}
            assertEquals("children",uri.lastPathSegment)
            return MatrixCursor(arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE)).apply {
                addRow(arrayOf("real-pdf","Existing.pdf",null))
                addRow(arrayOf(null,"Pending upload",null))
                if(privateMarker)addRow(arrayOf(null,WorkspaceProtocol.PRIVATE_MARKER,null))
            }
        }
    }
}
