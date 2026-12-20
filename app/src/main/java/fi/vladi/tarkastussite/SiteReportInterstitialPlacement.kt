package fi.vladi.tarkastussite

/** Opportunity is only a completed local export, never a delayed or general navigation ad. */
internal class SiteReportInterstitialPlacement {
    private data class Export(val screen: Int, val finishedAt: Long)
    private var export: Export? = null
    private var completedActions = 0

    fun completedLocalExport(name: String, screen: Int, eligible: Boolean, now: Long): Boolean {
        clear()
        if (!eligible) {
            completedActions = 0
            return false
        }
        if (screen == SiteNavigation.HOME || !GENERATED_REPORT.matches(name)) return false
        if (++completedActions < ACTIONS) return false
        completedActions = 0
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
        const val ACTIONS = 2
        const val MAX_WAIT_MS = 60_000L
        val GENERATED_REPORT = Regex(
            "(diary|time|tasks|estimate|offer|change|finance|safety|purchase|handover|warranty|checklist)-[a-f0-9-]+[.](pdf|xlsx)|bundle-[a-f0-9-]+[.]zip"
        )
    }
}
