package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class PremiumLeaseTest {
    private val user=AccountStatus(true,true,"test@example.com","uid",true,false)
    @Test fun leaseBoundToVerifiedAccountAndBothClocks(){
        val lease=PremiumLease.issue("uid",1_000_000L,1000L,2000L)
        assertTrue(lease.active(user,1000,2000))
        assertFalse(lease.active(user.copy(uid="other"),1000,2000))
        assertFalse(lease.active(user.copy(signedIn=false),1000,2000))
        assertFalse(lease.active(user.copy(verified=false),1000,2000))
        assertFalse(lease.active(user.copy(available=false),1000,2000))
        assertFalse(lease.active(user,301000,2000))
        assertFalse(lease.active(user,500,302000))
    }
    @Test fun serverExpiryLimitsLease(){
        val lease=PremiumLease.issue("uid",3000,1000,2000)
        assertTrue(lease.active(user,2999,3999))
        assertFalse(lease.active(user,3000,4000))
        assertTrue(runCatching{PremiumLease.issue("uid",1000,1000,2000)}.isFailure)
    }
}
