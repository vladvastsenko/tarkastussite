package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class GuestTrialTest {
    private val start = GuestTrial.Time(wall = 1000000000L, elapsed = 120L, boot = 10)
    private val new = requireNotNull(GuestTrial.start(null, start))

    @Test fun sevenDaysIncludingLastMillisecond() {
        val duration = GuestTrial.DURATION
        val last = start.copy(wall = start.wall + duration - 1, elapsed = start.elapsed + duration - 1)
        assertEquals(1L, new.observe(last).remaining)
        assertEquals(0L, new.observe(last).observe(last.copy(elapsed = last.elapsed + 1)).remaining)
    }

    @Test fun wallClockChangesDuringTheSameBootDoNotExtendTrial() {
        val rolledBack = start.copy(wall = start.wall - 1000, elapsed = start.elapsed + 50000)
        val checkpoint = new.observe(rolledBack)
        assertEquals(GuestTrial.DURATION - 50000, checkpoint.remaining)
        assertEquals(start.wall, checkpoint.time.wall)
        assertEquals(0L, checkpoint.observe(rolledBack.copy(boot = 11, elapsed = 50)).remaining)
    }

    @Test fun rebootSpendsWallTimeAndNeverRestartsAUsedTrial() {
        val restarted = start.copy(boot = 11, elapsed = 5, wall = start.wall + 2000)
        val second = new.observe(restarted)
        assertEquals(GuestTrial.DURATION - 2000, second.remaining)
        val expired = second.observe(restarted.copy(elapsed = restarted.elapsed + GuestTrial.DURATION)).copy(dismissed = true)
        assertEquals(0L, expired.remaining)
        assertTrue(expired.dismissed)
        assertNull(GuestTrial.start(second, restarted))
        assertNull(GuestTrial.start(expired, restarted))
    }

    @Test fun fullTrialOpensDriveOnlyWhileOnlineAndNotExpired() {
        val deadline = start.copy(wall = start.wall + GuestTrial.DURATION,
            elapsed = start.elapsed + GuestTrial.DURATION)
        val before = deadline.copy(wall = deadline.wall - 1, elapsed = deadline.elapsed - 1)
        assertTrue(GuestTrial.driveAllowed(true, true, false, GuestTrial.active(new.observe(before))))
        assertFalse(GuestTrial.driveAllowed(true, true, false, GuestTrial.active(new.observe(deadline))))
        assertFalse(GuestTrial.driveAllowed(true, false, false, true))
        assertFalse(GuestTrial.driveAllowed(false, true, false, true))
        assertTrue(GuestTrial.driveAllowed(true, true, true, false))
    }

    @Test fun trialCanOnlySuppressExistingAdEligibility() {
        assertFalse(GuestTrial.adsAllowed(true, new))
        val expired = new.copy(remaining = 0)
        assertTrue(GuestTrial.adsAllowed(true, expired))
        assertTrue(GuestTrial.adsAllowed(true, expired.copy(dismissed = true)))
        assertFalse(GuestTrial.adsAllowed(false, expired))
        assertFalse(GuestTrial.adsAllowed(false, null))
    }

    @Test fun onlyCheckoutOrTheFirebaseDeveloperBuildOffersTheTrial() {
        assertFalse(GuestTrial.offered(false, false, false))
        assertFalse(GuestTrial.offered(true, false, false))
        assertFalse(GuestTrial.offered(false, true, true))
        assertTrue(GuestTrial.offered(true, true, false))
        assertTrue(GuestTrial.offered(true, false, true))
    }

    @Test fun allCurrentUiLanguagesHaveTrialWording() {
        assertTrue(GuestTrialLabels.complete())
        assertEquals(GuestTrialLabels.get("en"), GuestTrialLabels.get("unknown-locale"))
    }
}
