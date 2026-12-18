package fi.vladi.tarkastussite

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** Separate from backed-up project settings. Site disables OS backup of this state. */
internal class GuestTrialStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("site_guest_trial", Context.MODE_PRIVATE)

    private fun time() = GuestTrial.Time(
        System.currentTimeMillis(), SystemClock.elapsedRealtime(),
        runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1)
    )

    private fun read(): GuestTrial.Record? {
        if (!prefs.contains("remaining")) return null
        return runCatching {
            val remaining = prefs.getLong("remaining", 0L)
            val wall = prefs.getLong("wall", 0L)
            val elapsed = prefs.getLong("elapsed", -1L)
            val boot = prefs.getInt("boot", -1)
            require(remaining in 0..GuestTrial.DURATION && wall > 0 && elapsed >= 0)
            GuestTrial.Record(remaining, GuestTrial.Time(wall, elapsed, boot), prefs.getBoolean("dismissed", false))
        }.getOrElse { GuestTrial.Record(0L, time()) }
    }

    private fun write(record: GuestTrial.Record) = prefs.edit()
        .putLong("remaining", record.remaining).putLong("wall", record.time.wall)
        .putLong("elapsed", record.time.elapsed).putInt("boot", record.time.boot)
        .putBoolean("dismissed", record.dismissed).commit()

    // Non-mutating check safe on Drive worker paths while the UI checkpoints time.
    fun activeNow(record: GuestTrial.Record?): Boolean = GuestTrial.active(record?.observe(time()))

    fun current(): GuestTrial.Record? {
        val record = read() ?: return null
        val updated = record.observe(time())
        if (updated != record && !write(updated)) return updated.copy(remaining = 0)
        return updated
    }

    fun start(): Boolean = GuestTrial.start(read(), time())?.let(::write) ?: false

    fun dismiss(): Boolean {
        val record = current() ?: return false
        return record.remaining == 0L && write(record.copy(dismissed = true))
    }
}
