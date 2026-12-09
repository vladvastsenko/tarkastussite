package fi.vladi.tarkastussite

import android.content.Intent
import android.net.Uri

/** Device recovery remains available without Premium; cloud copies use the separate signed-in flow. */
internal object SitePrivateBackupAccess {
    private val cacheName=Regex("backup-[a-f0-9-]+[.](zip|tsbackup)")

    fun isBackupExport(name:String)=cacheName.matches(name)

    fun deviceRestoreIntent()=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
        // Some providers do not recognize the legacy .tsbackup MIME type. The reader sniffs the stream.
        type="*/*"
        addCategory(Intent.CATEGORY_OPENABLE)
        putExtra(Intent.EXTRA_LOCAL_ONLY,true)
    }

    fun mayReadDeviceCopy(uri:Uri)=SitePdfDestination.isLocalDestination(uri)
    fun mayWriteDeviceCopy(premium:Boolean,uri:Uri)=premium && mayReadDeviceCopy(uri)
}
