package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class SiteGuideTest {
    @Test fun startupReminderWaitsForVisibleHomeAndIsNeverStacked() {
        assertTrue(shouldOfferSiteGuide(true, true, false, false, false))
        assertFalse(shouldOfferSiteGuide(false, true, false, false, false))
        assertFalse(shouldOfferSiteGuide(true, false, false, false, false))
        assertFalse(shouldOfferSiteGuide(true, true, true, false, false))
    }

    @Test fun currentSessionDismissalAndPermanentOptOutHaveDistinctEffects() {
        assertFalse(shouldOfferSiteGuide(true, true, false, true, false))
        assertTrue(shouldOfferSiteGuide(true, true, false, false, false))
        assertFalse(shouldOfferSiteGuide(true, true, false, false, true))
    }

    @Test fun reminderHasAllActiveLanguagesAndLanguageFallback() {
        assertTrue(SiteGuideLabels.complete())
        assertEquals("Больше не показывать", SiteGuideLabels.reminder("ru").dontShowAgain)
        assertEquals(SiteGuideLabels.reminder("en"), SiteGuideLabels.reminder("../unknown"))
    }
}
