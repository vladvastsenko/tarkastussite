package fi.vladi.tarkastussite

/** An in-memory, account-bound, short-lived server-verified permission. */
internal data class PremiumLease(val uid:String,val expiresAt:Long,val elapsedDeadline:Long){
    fun active(status:AccountStatus,now:Long,elapsed:Long):Boolean=
        status.available && status.signedIn && status.verified && status.uid==uid &&
            now<expiresAt && elapsed<elapsedDeadline
    companion object{
        private const val MAX_MS=300_000L
        fun issue(uid:String,serverExpiry:Long,now:Long,elapsed:Long):PremiumLease{
            require(uid.isNotBlank() && serverExpiry>now)
            val until=minOf(serverExpiry,now+MAX_MS)
            return PremiumLease(uid,until,elapsed+(until-now))
        }
    }
}
