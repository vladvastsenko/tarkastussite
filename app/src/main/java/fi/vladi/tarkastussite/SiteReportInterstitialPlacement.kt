package fi.vladi.tarkastussite

import java.util.concurrent.atomic.AtomicBoolean

/** This process-wide cap is shared by every Activity instance, including after rotation. */
internal class SiteReportInterstitialSession {
    private val attempted = AtomicBoolean()
    fun available() = !attempted.get()
    fun claim() = attempted.compareAndSet(false, true)

    companion object { val process = SiteReportInterstitialSession() }
}

/** Opportunity is only a completed local export, never a delayed or general navigation ad. */
internal class SiteReportInterstitialPlacement {
    private data class Export(val screen: Int, val finishedAt: Long)
    private var export: Export? = null

    fun completedLocalExport(name: String, screen: Int, eligible: Boolean, now: Long): Boolean {
        clear()
        if (!eligible || screen == SiteNavigation.HOME || !GENERATED_REPORT.matches(name)) return false
        export = Export(screen, now)
        return true
    }

    /** Consume before navigation, even if there is no ad or consent is no longer available. */
    fun consumeExplicitHome(from: Int, eligible: Boolean, now: Long): Boolean {
        val candidate = export
        clear()
        return candidate != null && candidate.screen == from && eligible &&
            now - candidate.finishedAt in 0L..MAX_WAIT_MS
    }

    fun clear() { export = null }

    private companion object {
        const val MAX_WAIT_MS = 60_000L
        val GENERATED_REPORT = Regex(
            "(diary|time|tasks|estimate|offer|change|finance|safety|purchase|handover|warranty|checklist)-[a-f0-9-]+[.](pdf|xlsx)|bundle-[a-f0-9-]+[.]zip"
        )
    }
}
