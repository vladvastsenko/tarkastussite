package fi.vladi.tarkastussite

import android.content.Intent
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DriveFolderSharingAndroidTest {
    @Test fun opensDriveHomeWithoutExportingSafGrantOrPrivateData() {
        val chooser = DriveFolderSharing.chooser()
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val target = if (Build.VERSION.SDK_INT >= 33) chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            else chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(target)
        assertEquals(Intent.ACTION_VIEW, target!!.action)
        assertEquals("https://drive.google.com/drive/my-drive", target.dataString)
        assertNull(target.clipData)
        assertNull(target.extras)
        assertEquals(0, target.flags)
    }

    @Test fun pdfDestinationsUseLocalPickerOrOnlyAnExactTransientTreeWriteGrant(){
        val expected=android.provider.DocumentsContract.buildTreeDocumentUri("test.site.common","root")
        val sibling=android.provider.DocumentsContract.buildTreeDocumentUri("test.site.common","other")
        val other=android.provider.DocumentsContract.buildTreeDocumentUri("test.site.other","root")
        val picker=SitePdfDestination.folderIntent(expected)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE,picker.action)
        assertNotEquals(0,picker.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertEquals(0,picker.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        val grant=Intent().setData(expected).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertTrue(SitePdfDestination.isExactWriteGrant(expected,grant))
        assertFalse(SitePdfDestination.isExactWriteGrant(expected,Intent(grant).setData(sibling)))
        assertFalse(SitePdfDestination.isExactWriteGrant(expected,Intent(grant).setData(other)))
        assertFalse(SitePdfDestination.isExactWriteGrant(expected,Intent().setData(expected).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)))
        assertFalse(SitePdfDestination.isExactWriteGrant(expected,null))
        val local=SitePdfDestination.deviceIntent("Test.pdf")
        assertEquals(Intent.ACTION_CREATE_DOCUMENT,local.action)
        assertEquals("application/pdf",local.type)
        assertTrue(local.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false))
        assertTrue(SitePdfDestination.isLocalDestination(android.net.Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADocuments")))
        assertFalse(SitePdfDestination.isLocalDestination(android.net.Uri.parse("content://com.google.android.apps.docs.storage/document/root")))
        assertTrue(SitePdfDestination.translationsComplete())
    }
}
