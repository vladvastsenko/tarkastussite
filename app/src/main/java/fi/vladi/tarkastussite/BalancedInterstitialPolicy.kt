package fi.vladi.tarkastussite

internal fun balancedInterstitialIntervalAllows(latestAge: Long?, previousAge: Long?): Boolean =
    (latestAge == null || latestAge >= 10 * 60_000L) &&
        (previousAge == null || previousAge >= 30 * 60_000L)

internal data class InterstitialTime(val wall: Long, val elapsed: Long, val boot: Int)

internal data class InterstitialHistory(
    val latest: InterstitialTime? = null,
    val previous: InterstitialTime? = null,
)

/** Only the pending SDK display reserves the immediate slot; only displays enter history. */
internal class BalancedInterstitialPacer(
    private val now: () -> InterstitialTime,
    private val read: () -> InterstitialHistory,
    private val write: (InterstitialHistory) -> Boolean,
) {
    internal class Reservation internal constructor() {
        var recorded = false
    }

    private var inFlight: Reservation? = null
    private var storageFailed = false

    private fun age(time: InterstitialTime, previous: InterstitialTime?) = previous?.let {
        if (time.boot >= 0 && time.boot == it.boot) time.elapsed - it.elapsed
        // Across boot or when boot count is unavailable, the elapsed time since
        // boot is a conservative lower bound and protects against a clock jump.
        else minOf(time.wall - it.wall, time.elapsed)
    }

    @Synchronized
    fun available(): Boolean {
        if (inFlight != null || storageFailed) return false
        return runCatching {
            val history = read()
            val time = now()
            balancedInterstitialIntervalAllows(
                latestAge = age(time, history.latest),
                previousAge = age(time, history.previous),
            )
        }.getOrDefault(false)
    }

    @Synchronized
    fun reserve(): Reservation? {
        if (!available()) return null
        return Reservation().also { inFlight = it }
    }

    @Synchronized
    fun displayed(reservation: Reservation) {
        if (inFlight !== reservation || reservation.recorded) return
        reservation.recorded = true
        storageFailed = !runCatching { write(InterstitialHistory(now(), read().latest)) }.getOrDefault(false)
    }

    @Synchronized
    fun release(reservation: Reservation) {
        if (inFlight === reservation) inFlight = null
    }
}
