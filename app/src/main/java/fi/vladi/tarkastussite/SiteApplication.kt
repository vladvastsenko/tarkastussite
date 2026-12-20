package fi.vladi.tarkastussite

import android.app.Application
import android.util.Log

class SiteApplication:Application(){
    override fun onCreate(){
        super.onCreate()
        SiteReviewSession.cleanupInterruptedSessions(cacheDir)
        // Application.onCreate runs once per process, not on rotation or document-picker return.
        // A completed encrypted export in cache is preserved for a pending picker result.
        if(!runCatching{BackupScratch.cleanup(cacheDir,filesDir)}.getOrDefault(false)){
            Log.w("SiteBackup","Some interrupted backup staging files could not be removed")
        }
    }
}
