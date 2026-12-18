package fi.vladi.tarkastussite

/** Device-local Premium trial; Drive operations additionally require validated Internet. */
internal object GuestTrial {
    const val DURATION = 7L * 24 * 60 * 60 * 1000

    data class Time(val wall: Long, val elapsed: Long, val boot: Int)
    data class Record(val remaining: Long, val time: Time, val dismissed: Boolean = false) {
        fun observe(now: Time): Record {
            if (remaining <= 0L) return this
            val elapsed = if (now.boot >= 0 && now.boot == time.boot) {
                if (now.elapsed < time.elapsed) remaining else now.elapsed - time.elapsed
            } else {
                if (now.wall < time.wall) remaining else now.wall - time.wall
            }
            return copy(
                remaining = (remaining - elapsed.coerceAtMost(remaining)).coerceAtLeast(0L),
                time = now.copy(wall = maxOf(now.wall, time.wall))
            )
        }
    }

    // The guest trial is device-local and never starts a Play purchase.
    fun offered(premiumOptionsEnabled: Boolean, checkoutEnabled: Boolean, developerBuild: Boolean) =
        premiumOptionsEnabled && (checkoutEnabled || developerBuild)

    fun active(record: Record?) = (record?.remaining ?: 0L) > 0L

    fun driveAllowed(premiumEnabled: Boolean, online: Boolean, paidOrQa: Boolean, activeTrial: Boolean) =
        premiumEnabled && online && (paidOrQa || activeTrial)

    fun adsAllowed(baselineAllowsAds: Boolean, record: Record?) = baselineAllowsAds && !active(record)

    fun start(previous: Record?, now: Time): Record? =
        if (previous == null && now.wall > 0 && now.elapsed >= 0) Record(DURATION, now) else null
}
