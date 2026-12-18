package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class SitePaidPremiumBadgeTest {
    @Test fun onlyVerifiedPlayEvidenceColorsTheIconGold() {
        assertEquals(0xffa8750a.toInt(), SitePaidPremiumBadge.tint(SitePaidPremiumBadge.show(true,false){true}))
        assertEquals(SiteSuiteStyle.ACCENT, SitePaidPremiumBadge.tint(SitePaidPremiumBadge.show(true,false){false}))
    }
    @Test fun trialAndDeveloperBypassesCannotStandInForPurchaseEvidence() {
        assertFalse(SitePaidPremiumBadge.show(false,false){ error("Trial is not paid evidence") })
        assertFalse(SitePaidPremiumBadge.show(true,true){ error("Developer access is not paid evidence") })
    }
}
