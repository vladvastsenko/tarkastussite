package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class BalancedInterstitialPolicyTest {
    @Test fun noHistoryAndSecondAtTenMinutes() {
        assertTrue(balancedInterstitialIntervalAllows(null, null))
        assertFalse(balancedInterstitialIntervalAllows(599_999L, null))
        assertTrue(balancedInterstitialIntervalAllows(600_000L, null))
    }

    @Test fun thirdWaitsForBothTheRollingWindowAndCooldown() {
        assertFalse(balancedInterstitialIntervalAllows(1_199_999L, 1_799_999L))
        assertTrue(balancedInterstitialIntervalAllows(1_200_000L, 1_800_000L))
        assertFalse(balancedInterstitialIntervalAllows(599_999L, 1_800_000L))
    }

    @Test fun clockRollbackFailsClosed() {
        assertFalse(balancedInterstitialIntervalAllows(-1L, null))
        assertFalse(balancedInterstitialIntervalAllows(600_000L, -1L))
    }
}
