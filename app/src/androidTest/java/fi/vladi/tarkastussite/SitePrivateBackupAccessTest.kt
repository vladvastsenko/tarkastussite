package fi.vladi.tarkastussite

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SitePrivateBackupAccessTest {
    @Test fun personalRecoveryRequiresPremiumAndRejectsAStubbedDriveResult(){
        val picker=SitePrivateBackupAccess.deviceRestoreIntent()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,picker.action)
        assertTrue(picker.hasCategory(Intent.CATEGORY_OPENABLE))
        assertTrue(picker.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false))
        val device=Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload%2Fbackup.tsbackup")
        assertFalse(SitePrivateBackupAccess.mayReadDeviceCopy(false,device))
        assertTrue(SitePrivateBackupAccess.mayReadDeviceCopy(true,device))
        assertFalse(SitePrivateBackupAccess.mayReadDeviceCopy(true,Uri.parse("content://com.google.android.apps.docs.storage/document/old-backup")))
    }

    @Test fun aPrivateBackupWriteNeedsActivePremiumAndAnOnDeviceDestination(){
        val device=Uri.parse("content://com.android.providers.downloads.documents/document/backup.zip")
        val drive=Uri.parse("content://com.google.android.apps.docs.storage/document/backup.zip")
        assertFalse(SitePrivateBackupAccess.mayWriteDeviceCopy(false,device))
        assertTrue(SitePrivateBackupAccess.mayWriteDeviceCopy(true,device))
        assertFalse(SitePrivateBackupAccess.mayWriteDeviceCopy(true,drive))
        assertFalse(SitePrivateBackupAccess.mayWriteDeviceCopy(false,drive))
        assertTrue(SitePrivateBackupAccess.isBackupExport("backup-abcdef.zip"))
        assertTrue(SitePrivateBackupAccess.isBackupExport("backup-abcdef.tsbackup"))
        assertFalse(SitePrivateBackupAccess.isBackupExport("bundle-abcdef.zip"))
    }
}
