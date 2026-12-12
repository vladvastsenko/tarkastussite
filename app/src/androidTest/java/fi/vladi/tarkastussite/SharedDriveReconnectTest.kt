package fi.vladi.tarkastussite

import android.app.Activity
import android.content.Intent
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

    private val privateTree=DocumentsContract.buildTreeDocumentUri("test.site.documents","private-backups")
    private val oldTree=DocumentsContract.buildTreeDocumentUri("test.site.documents","old-team-folder")

    private inner class Selection {
        val persisted=mutableSetOf<Uri>()
        var saved:String?=null
        var acquireCount=0
        var rejectGrant=false
        fun result(
            folder:Uri=tree, flags:Int=WorkspaceAccess.GRANT, resultCode:Int=Activity.RESULT_OK,
            pickerAuthorization:String?="site-saf-v1", currentAuthorization:String?="site-saf-v1",
        ):Boolean=WorkspaceAccess.acceptSharedPickerResult(
            resultCode,Intent().setData(folder).addFlags(flags),pickerAuthorization,currentAuthorization,saved,privateTree.toString(),
            {uri,grant->
                assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,grant)
                acquireCount++
                if(rejectGrant)throw SecurityException("Provider refused new grant")
                persisted+=uri
            },
            persisted::contains,
            {uri,uid->assertEquals("site-saf-v1",uid);saved=uri},
            {uri,_ -> persisted.remove(uri)},
        )
    }

    @Test fun pickerResultNeedsOnlyAndroidGrantAndPersistsAgainAfterReinstall(){
        val launch=WorkspaceAccess.sharedPickerIntent()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE,launch.action)
        assertTrue((launch.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)
        assertEquals(0,launch.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val state=Selection()
        // The real picker handler needs no connectivity or provider network query.
        assertTrue(state.result())
        assertEquals(tree.toString(),state.saved)
        assertTrue(state.result(flags=0)) // Provider may omit flags when the grant already exists.
        assertEquals(1,state.acquireCount)
        state.persisted.clear() // Android grants and app preferences are removed on reinstall.
        state.saved=null
        assertTrue(state.result())
        assertEquals(2,state.acquireCount)
    }

    @Test fun oldFolderAndPrivateBackupSurviveAnUnusablePickerResult(){
        val state=Selection()
        assertTrue(state.result(oldTree))
        state.persisted+=privateTree
        assertThrows(IllegalArgumentException::class.java){
            state.result(flags=Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        assertThrows(IllegalArgumentException::class.java){state.result(privateTree)}
        assertThrows(IllegalStateException::class.java){state.result(currentAuthorization="stale-authorization")}
        assertFalse(state.result(resultCode=Activity.RESULT_CANCELED))
        state.rejectGrant=true
        assertThrows(SecurityException::class.java){state.result()}
        assertEquals(oldTree.toString(),state.saved)
        assertEquals(setOf(oldTree,privateTree),state.persisted)
        state.rejectGrant=false
        assertTrue(state.result(flags=Intent.FLAG_GRANT_READ_URI_PERMISSION))
        assertEquals(setOf(tree,privateTree),state.persisted)
    }

    @Test @SdkSuppress(minSdkVersion=29)
    fun nonemptyFolderWithDelayedChildListingCanBeSelectedAgain(){
        val provider=FolderProvider()
        val remote=SafWorkspace(ContentResolver.wrap(provider),tree)
        val state=Selection()
        assertTrue(state.result())
        state.persisted.clear()
        provider.failList=true
        assertThrows(IllegalStateException::class.java){WorkspaceProtocol.validateSelection(remote)}
        val before=provider.queries
        assertTrue(state.result())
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
