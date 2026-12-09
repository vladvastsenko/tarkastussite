package fi.vladi.tarkastussite

import android.app.Activity

/** No SDK, account or network in the default local-only build. */
internal class SiteAccount(activity:Activity) {
    val enabled=false
    val checkoutEnabled=false
    val trialServerEnabled=false
    val registrationReady=false
    val purchaseReady=false
    val price:String?=null
    val pending=false
    fun premium()=false
    fun developerFree()=false
    fun setDeveloperFree(free:Boolean)=false
    fun offlinePremium()=false
    fun verifiedTrial()=false
    fun startAccountTrial(localTrialEndsAt:Long?,done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun adsAllowed()=false
    fun refresh(done:()->Unit)=done()
    fun buy(done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun registerEmail(email:String,password:String,done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun registerGoogle(done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun signInEmail(email:String,password:String,done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun resetPassword(email:String,done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun verifyEmail(done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun status()=AccountStatus(false)
    fun signIn(done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun signOut(done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun delete(done:(AccountResult)->Unit)=done(AccountResult.FAILED)
    fun close(){}
}
