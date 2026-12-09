package fi.vladi.tarkastussite

import java.security.MessageDigest
import java.util.Locale

/** Client-only QA mode. Not a real paid entitlement or a server authorization boundary.
 * Only the dedicated developer build can activate it. Never use for Play checkout. */
internal object DeveloperPremium {
    // Same verified tester as Cloud/Pro, represented by normalized email digest.
    private const val TESTER="c3d82442e84a2e4033cd12371aadabec9db332758b7c79104de654d84d7e16ce"
    private fun hash(value:String)=MessageDigest.getInstance("SHA-256")
        .digest(value.lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
        .joinToString(""){ "%02x".format(Locale.ROOT,it.toInt() and 255) }
    fun eligible(enabled:Boolean,status:AccountStatus):Boolean =
        enabled && status.available && status.signedIn && !status.uid.isNullOrBlank() &&
            status.verified && status.google && status.email?.let{hash(it)==TESTER}==true
    private const val FREE_UID = "free_uid"

    /** A local QA choice, keyed to the verified tester, not a subscription credential. */
    class Selection(private val readFreeUid:()->String?,private val writeFreeUid:(String?)->Boolean) {
        fun free(enabled:Boolean,status:AccountStatus):Boolean =
            eligible(enabled,status) && readFreeUid()==status.uid
        fun premium(enabled:Boolean,status:AccountStatus):Boolean =
            eligible(enabled,status) && !free(enabled,status)
        fun select(enabled:Boolean,status:AccountStatus,free:Boolean):Boolean =
            eligible(enabled,status) && writeFreeUid(if(free)status.uid else null)
        fun reset() { writeFreeUid(null) }
    }

    fun selection(prefs:android.content.SharedPreferences)=Selection(
        { prefs.getString(FREE_UID,null) },
        { uid -> prefs.edit().apply {
            if(uid==null)remove(FREE_UID) else putString(FREE_UID,uid)
        }.commit() }
    )
}

/** An explicitly selected developer Free session never inherits an offline unlock from a trial. */
internal fun siteOfflineEntitled(developerFree:Boolean,premium:Boolean,guestTrial:Boolean):Boolean {
    return !developerFree && (premium || guestTrial)
}
