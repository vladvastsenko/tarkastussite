package fi.vladi.tarkastussite

import java.security.MessageDigest
import java.util.Locale

/** Client-only QA mode. Not a real paid entitlement or a server authorization boundary.
 * Only the dedicated developer build can activate it. Never use for Play checkout. */
internal object DeveloperPremium {
    // Same verified tester as Cloud/Pro, represented by normalized email digest.
    private const val TESTER="c3d82442e84a2e4033cd12371aadabec9db332758b7c79104de654d84d7e16ce"
    private data class Selection(val uid:String,val free:Boolean)
    @Volatile private var selection:Selection?=null
    private fun hash(value:String)=MessageDigest.getInstance("SHA-256")
        .digest(value.lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
        .joinToString(""){ "%02x".format(Locale.ROOT,it.toInt() and 255) }
    fun eligible(enabled:Boolean,status:AccountStatus):Boolean =
        enabled && status.available && status.signedIn && !status.uid.isNullOrBlank() &&
            status.verified && status.google && status.email?.let{hash(it)==TESTER}==true
    fun premium(enabled:Boolean,status:AccountStatus):Boolean =
        eligible(enabled,status) && selection?.let{it.uid==status.uid && it.free}!=true
    fun select(enabled:Boolean,status:AccountStatus,free:Boolean):Boolean {
        if(!eligible(enabled,status))return false
        selection=Selection(requireNotNull(status.uid),free)
        return true
    }
    fun reset(){selection=null}
    fun workspaceAllowed(enabled:Boolean,status:AccountStatus):Boolean =
        !enabled || premium(enabled,status)
}
