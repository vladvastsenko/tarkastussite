package fi.vladi.tarkastussite

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** Installation-wide history and process-wide coordination between Activity instances. */
internal object BalancedInterstitialRate {
    private const val PREFS = "balanced_interstitial_rate_v1"
    private const val LAST = "last"
    private const val EARLIER = "earlier"
    @Volatile private var shared: BalancedInterstitialPacer? = null

    private fun InterstitialTime.encode() = "$wall:$elapsed:$boot"
    private fun decode(value: String?): InterstitialTime? {
        val fields = value?.split(':') ?: return null
        require(fields.size == 3)
        return InterstitialTime(fields[0].toLong(), fields[1].toLong(), fields[2].toInt())
    }

    @Synchronized
    private fun get(context: Context): BalancedInterstitialPacer {
        shared?.let { return it }
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pacer = BalancedInterstitialPacer(
            now = {
                InterstitialTime(System.currentTimeMillis(), SystemClock.elapsedRealtime(),
                    runCatching { Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1))
            },
            read = { InterstitialHistory(decode(prefs.getString(LAST, null)), decode(prefs.getString(EARLIER, null))) },
            write = { prefs.edit().putString(LAST, it.latest?.encode()).putString(EARLIER, it.previous?.encode()).commit() },
        )
        shared = pacer
        return pacer
    }

    fun available(context: Context) = runCatching { get(context).available() }.getOrDefault(false)
    fun reserve(context: Context) = runCatching { get(context).reserve() }.getOrNull()
    fun displayed(reservation: BalancedInterstitialPacer.Reservation) { shared?.displayed(reservation) }
    fun release(reservation: BalancedInterstitialPacer.Reservation) { shared?.release(reservation) }
}
