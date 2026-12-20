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

    private class Fixture {
        var time = InterstitialTime(wall = 100_000_000L, elapsed = 2_000_000L, boot = 1)
        var history = InterstitialHistory()
        var writes = 0
        var failWrites = false

        fun restart() = BalancedInterstitialPacer({ time }, { history }) {
            if (failWrites) false else {
                history = it
                writes++
                true
            }
        }

        fun advance(ms: Long) {
            time = time.copy(wall = time.wall + ms, elapsed = time.elapsed + ms)
        }
    }

    @Test fun duplicateTapsAndFailedOrNotReadySdkDoNotEnterHistory() {
        val f = Fixture()
        val p = f.restart()
        assertTrue(p.available()) // A placement without an already loaded ad asks no reservation.
        assertEquals(0, f.writes)
        val failed = checkNotNull(p.reserve())
        assertNull(p.reserve())
        p.release(failed) // No onAdShowed callback.
        val next = checkNotNull(p.reserve())
        p.displayed(failed) // Delayed duplicate/foreign callbacks do not alter the current reservation.
        p.release(failed)
        assertFalse(p.available())
        assertEquals(0, f.writes)
        p.displayed(next)
        f.advance(100L)
        p.displayed(next)
        assertEquals(1, f.writes)
        p.release(next)
        f.advance(599_900L)
        assertTrue(p.available())
    }

    @Test fun restartRetainsTwoDisplayTimesAndBothExactBoundaries() {
        val f = Fixture()
        val p = f.restart()
        fun show(pacer: BalancedInterstitialPacer) {
            val reservation = checkNotNull(pacer.reserve())
            pacer.displayed(reservation)
            pacer.release(reservation)
        }
        show(p)
        f.advance(599_999L)
        val restarted = f.restart()
        assertFalse(restarted.available())
        f.advance(1L)
        show(restarted)
        f.advance(1_199_999L)
        assertFalse(f.restart().available())
        f.advance(1L)
        assertTrue(f.restart().available())
    }

    @Test fun rebootAndClockChangesCannotImmediatelyResetThePacing() {
        val f = Fixture()
        val p = f.restart()
        val shown = checkNotNull(p.reserve())
        p.displayed(shown)
        p.release(shown)
        f.time = f.time.copy(wall = f.time.wall + 9_000_000L)
        assertFalse(f.restart().available()) // Same-boot clock adjustment.
        f.time = f.time.copy(elapsed = 10L, boot = 2)
        assertFalse(f.restart().available()) // Reboot with a forward-adjusted wall clock.
    }

    @Test fun missingHistoryWriteDisablesAdsForTheRunningProcess() {
        val f = Fixture()
        f.failWrites = true
        val p = f.restart()
        val shown = checkNotNull(p.reserve())
        p.displayed(shown)
        p.release(shown)
        f.advance(1_900_000L)
        assertFalse(p.available())
    }
}
