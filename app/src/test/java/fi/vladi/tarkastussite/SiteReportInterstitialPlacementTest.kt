package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class SiteReportInterstitialPlacementTest {
    private val gate = SiteReportInterstitialPlacement()
    private val name = "diary-abc.pdf"

    private fun arm(report: String = name) {
        assertFalse(gate.completedLocalExport(report, 2, true, 99))
        assertTrue(gate.completedLocalExport(report, 2, true, 100))
    }

    @Test fun onlyLocalGeneratedReportsArmOutsideHomeWhenEligible() {
        for (excluded in listOf("backup-abc.tsbackup", "backup-abc.zip", "tep-abc.zip",
            "shared-abc.pdf", "drive-preview-123.pdf", "../diary-abc.pdf")) {
            assertFalse(excluded, gate.completedLocalExport(excluded, 2, true, 100))
        }
        assertFalse(gate.completedLocalExport(name, SiteNavigation.HOME, true, 100))
        assertFalse(gate.completedLocalExport(name, 2, false, 100))
        assertFalse(gate.consumeExplicitHome(2, true, 101))
        for (included in listOf(name, "time-abc.xlsx", "bundle-abc.zip")) {
            arm(included)
            assertTrue(gate.consumeExplicitHome(2, true, 101))
            assertFalse(gate.consumeExplicitHome(2, true, 102))
        }
    }

    @Test fun losingEligibilityChangingScreenLeavingOrWaitingConsumesInsteadOfShowingLate() {
        arm()
        assertFalse(gate.consumeExplicitHome(2, false, 150))
        assertFalse(gate.consumeExplicitHome(2, true, 151))
        arm()
        assertFalse(gate.consumeExplicitHome(3, true, 150))
        assertFalse(gate.consumeExplicitHome(2, true, 151))
        arm()
        assertFalse(gate.consumeExplicitHome(2, true, 60_101))
        arm()
        gate.clear()
        assertFalse(gate.consumeExplicitHome(2, true, 150))
    }

    @Test fun ordinaryNavigationAndOneCompletedExportCannotTriggerAnAd() {
        assertFalse(gate.completedLocalExport(name, 2, true, 100))
        assertFalse(gate.consumeExplicitHome(2, true, 101))
        assertTrue(gate.completedLocalExport(name, 2, true, 102))
        assertTrue(gate.consumeExplicitHome(2, true, 103))
        assertFalse(gate.completedLocalExport(name, 2, true, 104))
        assertFalse(gate.consumeExplicitHome(2, true, 105))
    }
}
