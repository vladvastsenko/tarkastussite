package fi.vladi.tarkastussite

/** Last explicitly accepted subscription period; independent of the short Drive lease. */
internal data class OfflinePremiumProof(
    val uid: String,
    val expiration: Long,
    val verifiedWall: Long,
    val verifiedElapsed: Long,
    val verifiedBoot: Int,
    val highWater: Long = verifiedWall,
) {
    /** Use both clocks on the verification boot; after reboot reject rollback behind high-water.
     * With no network there is no tamper-proof clock across a reboot. */
    fun time(wall: Long, elapsed: Long, boot: Int): Long? {
        if (elapsed < 0 || wall < 0) return null
        if (boot >= 0 && verifiedBoot >= 0 && boot < verifiedBoot) return null
        if (boot == verifiedBoot && boot >= 0) {
            if (elapsed < verifiedElapsed) return null
            val advanced = runCatching { Math.addExact(verifiedWall, elapsed - verifiedElapsed) }.getOrNull() ?: return null
            return maxOf(wall, advanced, highWater)
        }
        return wall.takeIf { it >= highWater }
    }
    fun effectiveTime(status: AccountStatus, wall: Long, elapsed: Long, boot: Int): Long? =
        if (status.available && status.signedIn && status.verified && status.uid == uid)
            time(wall, elapsed, boot)?.takeIf { it < expiration }
        else null
}
