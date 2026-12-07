package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class VerifiedSiteTrialTest {
    private val now=1_000_000L
    private val end=now+GuestTrial.DURATION
    private val live=now+120_000L
    private val response = mapOf(
        "uid" to "site-user","source" to "trial","eligible" to true,"state" to "TRIAL",
        "verifiedAt" to now,"offlineExpiresAt" to end,"expiresAt" to live,
    )

    @Test fun onlyExplicitServerTrialCanUnlockTeamAccess(){
        assertEquals(VerifiedSiteTrial.Proof(now,live,end),VerifiedSiteTrial.parse(response,"site-user"))
        assertNull(VerifiedSiteTrial.parse(mapOf("uid" to "site-user","source" to "trial","eligible" to false),"site-user"))
        assertThrows(IllegalArgumentException::class.java){VerifiedSiteTrial.parse(response,"other-user")}
        assertThrows(IllegalArgumentException::class.java){VerifiedSiteTrial.parse(response+("source" to "paid"),"site-user")}
        assertThrows(IllegalArgumentException::class.java){VerifiedSiteTrial.parse(response+("state" to "ACTIVE"),"site-user")}
    }

    @Test fun noLeasePastTheVerifiedTrialOrPastAnExistingGuestWindow(){
        assertThrows(IllegalArgumentException::class.java){VerifiedSiteTrial.parse(response+("offlineExpiresAt" to end+1),"site-user")}
        assertThrows(IllegalArgumentException::class.java){VerifiedSiteTrial.parse(response+("expiresAt" to end+1),"site-user")}
        assertThrows(IllegalArgumentException::class.java){VerifiedSiteTrial.parse(response+("expiresAt" to now),"site-user")}
        assertThrows(IllegalArgumentException::class.java){VerifiedSiteTrial.parse(response,"site-user",end-1)}
    }
}
