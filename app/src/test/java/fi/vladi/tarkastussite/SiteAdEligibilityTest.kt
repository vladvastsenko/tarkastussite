package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class SiteAdEligibilityTest {
    @Test fun explicitProductionIsRequiredAndUnknownOrSignedInStatusRemainsAdFreeWithoutBackend(){
        val guest=AccountStatus(true)
        val signedIn=AccountStatus(true,true,"fixture@example.invalid","test-uid",true,true)
        assertFalse(SiteAdEligibility.withoutBackend(developer=false,production=false,status=guest))
        assertTrue(SiteAdEligibility.withoutBackend(developer=true,production=false,status=guest))
        assertTrue(SiteAdEligibility.withoutBackend(developer=false,production=true,status=guest))
        assertFalse(SiteAdEligibility.withoutBackend(developer=false,production=true,status=AccountStatus(false)))
        assertFalse(SiteAdEligibility.withoutBackend(developer=false,production=true,status=signedIn))
    }

    @Test fun activeGuestTrialStillSuppressesAnEligibleProductionFreeBanner(){
        val trial=requireNotNull(GuestTrial.start(null, GuestTrial.Time(wall=1000L,elapsed=100L,boot=1)))
        val free=SiteAdEligibility.withoutBackend(false,true,AccountStatus(true))
        assertFalse(GuestTrial.adsAllowed(free,trial))
        assertTrue(GuestTrial.adsAllowed(free,null))
    }
}
