package fi.vladi.tarkastussite

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** Use the system DocumentsUI's local roots, never a generic app/provider chooser. */
internal object SiteLocalDocuments {
    private val packages=setOf("com.android.documentsui","com.google.android.documentsui")
    fun restrict(context:Context,intent:Intent):Intent {
        require(intent.action == Intent.ACTION_OPEN_DOCUMENT || intent.action == Intent.ACTION_CREATE_DOCUMENT)
        val copy=Intent(intent).putExtra(Intent.EXTRA_LOCAL_ONLY,true)
        val picker=context.packageManager.queryIntentActivities(copy,
            PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY)
            .firstOrNull{it.activityInfo.packageName in packages}?.activityInfo
            ?: throw android.content.ActivityNotFoundException("Local system document picker unavailable")
        return copy.setComponent(ComponentName(picker.packageName,picker.name))
    }
}
