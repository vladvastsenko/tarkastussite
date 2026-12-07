package fi.vladi.tarkastussite

/** Existing verifyPremium callable: trial state must be explicit, verified and UID-bound. */
internal object VerifiedSiteTrial {
    data class Proof(val serverNow:Long,val cloudUntil:Long,val offlineUntil:Long)
    fun parse(response:Map<*,*>,uid:String,localTrialEndsAt:Long?=null):Proof? {
        require(uid.isNotBlank() && response["uid"]==uid && response["source"]=="trial")
        if(response["eligible"]==false)return null
        require(response["eligible"]==true && response["state"]=="TRIAL")
        val verified=requireNotNull(response["verifiedAt"] as? Number).toLong()
        val end=requireNotNull(response["offlineExpiresAt"] as? Number).toLong()
        val online=requireNotNull(response["expiresAt"] as? Number).toLong()
        require(verified>0 && end>verified && end-verified<=GuestTrial.DURATION)
        require(online>verified && online<=end)
        require(localTrialEndsAt==null || end<=localTrialEndsAt)
        return Proof(verified,online,end)
    }
}
