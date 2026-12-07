package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class SiteOfflinePolicyTest {
    @Test fun liveValidationDoesNotTreatCaptiveWifiAsInternetAtStartup() {
        val link=ValidatedLinkState()
        assertFalse(link.update(false,0))
        assertFalse(link.update(false,40_000))
        assertNull(link.nextCheck(40_000))
        assertTrue(link.update(true,40_001))
    }
    @Test fun linkHandoffIsDebouncedAndThenReopensWithoutAnAdDependency() {
        val link=ValidatedLinkState()
        assertTrue(link.update(true,100))
        assertTrue(link.update(false,101))
        assertEquals(1_000L,link.nextCheck(601))
        assertTrue(link.update(true,750))
        assertNull(link.nextCheck(750))
        assertTrue(link.update(false,900))
        assertFalse(link.update(false,2_400))
        assertTrue(link.update(true,4_000))
        assertNull(link.nextCheck(4_000))
    }
    @Test fun paidPeriodSurvivesProcessRestartAndNormalRebootButNotExpiryOrRollback() {
        val status=AccountStatus(true,true,"test@example.com","same",true,false)
        val record=OfflinePremiumProof("same",12_000,10_000,1_000,3)
        assertEquals(11_500L,record.effectiveTime(status,10_000,2_500,3))
        assertNull(record.effectiveTime(status,9_000,3_000,3))
        val persisted=record.copy(highWater=11_500)
        assertEquals(11_600L,persisted.effectiveTime(status,11_600,50,4))
        assertNull(persisted.effectiveTime(status,11_000,50,4))
        assertNull(persisted.effectiveTime(status,12_000,50,4))
        assertNull(persisted.effectiveTime(status.copy(uid="other"),11_700,50,4))
        assertNull(persisted.effectiveTime(status.copy(verified=false),11_700,50,4))
    }
    @Test fun allCurrentLanguagesHaveOfflineContent() {
        assertEquals(Labels.names.keys.map { if(it=="nb")"no" else it }.toSet(),SiteOfflineLabels.languages())
        for(code in Labels.names.keys){
            val copy=SiteOfflineLabels.get(code)
            assertTrue(code,listOf(copy.title,copy.note,copy.retry,copy.learn,copy.benefit,copy.documents,copy.network,copy.subscription).all{it.isNotBlank()})
            if(code!="en")assertNotEquals(code,SiteOfflineLabels.get("en"),copy)
        }
    }
}
