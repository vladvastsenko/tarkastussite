package fi.vladi.tarkastussite

import android.app.Activity

/** No SDK, account or network in the default local-only build. */
internal class SiteAccount(activity:Activity) {
    val enabled=false
    fun status()=AccountStatus(false)
    fun signIn(done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun signOut(done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun delete(done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun close(){}
}
