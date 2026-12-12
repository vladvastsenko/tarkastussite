package fi.vladi.tarkastussite

/** Private developer build only. This flag is never a paid production entitlement. */
internal object DeveloperPremium {
    class Selection(private val readFree:()->Boolean,private val writeFree:(Boolean)->Boolean){
        fun free(enabled:Boolean)=enabled && readFree()
        fun premium(enabled:Boolean)=enabled && !readFree()
        fun select(enabled:Boolean,free:Boolean)=enabled && writeFree(free)
    }
    fun selection(prefs:android.content.SharedPreferences)=Selection(
        {prefs.getBoolean("developer_free",false)},
        {prefs.edit().putBoolean("developer_free",it).commit()}
    )
}
internal fun siteOfflineEntitled(developerFree:Boolean,premium:Boolean,guestTrial:Boolean):Boolean =
    !developerFree && (premium || guestTrial)
