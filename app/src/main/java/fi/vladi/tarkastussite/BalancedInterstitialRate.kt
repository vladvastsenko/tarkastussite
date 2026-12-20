package fi.vladi.tarkastussite

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** Rolling cap on confirmed SDK displays, not requests, loads, or failed attempts. */
internal object BalancedInterstitialRate {
    private const val PREFS = "balanced_interstitial_rate_v1"
    private const val LAST = "last"
    private const val EARLIER = "earlier"
    internal class Reservation internal constructor() {
        var recorded = false
    }

    private var inFlight: Reservation? = null
    private var storageFailed = false

    private data class Mark(val wall: Long, val elapsed: Long, val boot: Int) {
        fun encode() = "$wall:$elapsed:$boot"
    }

    private fun now(context: Context) = Mark(
        System.currentTimeMillis(),
        SystemClock.elapsedRealtime(),
        runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1),
    )

    private fun mark(value: String?): Mark? {
        val fields = value?.split(':') ?: return null
        require(fields.size == 3)
        return Mark(fields[0].toLong(), fields[1].toLong(), fields[2].toInt())
    }

    private fun age(now: Mark, previous: Mark?) = previous?.let {
        if (now.boot >= 0 && now.boot == it.boot) now.elapsed - it.elapsed
        else now.wall - it.wall
    }

    @Synchronized
    fun available(context: Context): Boolean {
        if (inFlight != null || storageFailed) return false
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = now(context)
            balancedInterstitialIntervalAllows(
                latestAge = age(now, mark(prefs.getString(LAST, null))),
                previousAge = age(now, mark(prefs.getString(EARLIER, null))),
            )
        }.getOrDefault(false)
    }

    @Synchronized
    fun reserve(context: Context): Reservation? {
        if (!available(context)) return null
        return Reservation().also { inFlight = it }
    }

    @Synchronized
    fun displayed(context: Context, reservation: Reservation) {
        if (inFlight !== reservation || reservation.recorded) return
        reservation.recorded = true
        storageFailed = !runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(EARLIER, prefs.getString(LAST, null))
                .putString(LAST, now(context).encode())
                .commit()
        }.getOrDefault(false)
    }

    @Synchronized
    fun release(reservation: Reservation) {
        if (inFlight === reservation) inFlight = null
    }
}
