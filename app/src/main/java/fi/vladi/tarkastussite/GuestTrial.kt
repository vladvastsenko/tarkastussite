package fi.vladi.tarkastussite

/** An ad-free preview, never a paid lease or permission to register or access account-bound Drive. */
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

    // A Firebase test build already exposes guest test ads. This does not grant developer Premium.
    fun offered(accountsEnabled: Boolean, checkoutEnabled: Boolean, developerBuild: Boolean) =
        accountsEnabled && (checkoutEnabled || developerBuild)

    fun adsAllowed(baselineAllowsAds: Boolean, record: Record?) =
        baselineAllowsAds && (record?.remaining ?: 0L) <= 0L

    fun start(previous: Record?, now: Time): Record? =
        if (previous == null && now.wall > 0 && now.elapsed >= 0) Record(DURATION, now) else null
}
