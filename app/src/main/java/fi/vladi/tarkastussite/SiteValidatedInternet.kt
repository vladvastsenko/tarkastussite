package fi.vladi.tarkastussite

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Validation, not a radio/Wi-Fi indicator and not an advertising response. */
internal class ValidatedLinkState(private val graceMs: Long = 1_500) {
    private var hasValidated = false
    private var lossAt: Long? = null
    fun update(validated: Boolean, elapsed: Long): Boolean {
        if (validated) {
            hasValidated = true
            lossAt = null
            return true
        }
        if (!hasValidated) return false
        val loss = lossAt ?: elapsed.also { lossAt = it }
        return elapsed >= loss && elapsed - loss < graceMs
    }
    fun nextCheck(elapsed: Long): Long? = lossAt?.let { (graceMs - (elapsed - it)).takeIf { delta -> delta > 0 } }
}

internal class SiteValidatedInternet(context: Context, private val changed: (Boolean) -> Unit) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val state = ValidatedLinkState()
    private var registered = false
    private var closed = false
    @Volatile var online = false
        private set
    private val sample = Runnable { check() }
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { main.post(sample) }
        override fun onLost(network: Network) { main.post(sample) }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { main.post(sample) }
        override fun onUnavailable() { main.post(sample) }
    }
    fun start() {
        if (closed) return
        if (!registered) registered = runCatching { manager.registerDefaultNetworkCallback(callback) }.isSuccess
        check()
    }
    fun validated():Boolean = runCatching {
            val network = manager.activeNetwork ?: return@runCatching false
            val caps = manager.getNetworkCapabilities(network)
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
    fun check() {
        if (closed) return
        val validated = validated()
        val now = SystemClock.elapsedRealtime()
        val wasOnline = online
        online = state.update(validated, now)
        main.removeCallbacks(sample)
        state.nextCheck(now)?.let { main.postDelayed(sample, it) }
        if (wasOnline != online) changed(online)
    }
    fun close() {
        closed = true
        main.removeCallbacksAndMessages(null)
        if (registered) runCatching { manager.unregisterNetworkCallback(callback) }
    }
}
