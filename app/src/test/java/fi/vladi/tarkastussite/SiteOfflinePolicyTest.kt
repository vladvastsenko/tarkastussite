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
    @Test fun playGraceIsBoundedWithMonotonicAndRebootChecks() {
        val record=PlayOfflineLease(12_000,10_000,1_000,3)
        assertTrue(record.valid())
        assertEquals(11_500L,record.clock(GuestTrial.Time(10_000,2_500,3)))
        assertEquals(record.until,record.clock(GuestTrial.Time(9_000,3_000,3)))
        val persisted=record.copy(high=11_500)
        assertEquals(11_600L,persisted.clock(GuestTrial.Time(11_600,50,4)))
        assertNull(persisted.clock(GuestTrial.Time(11_000,50,4)))
        assertNull(persisted.clock(GuestTrial.Time(11_700,50,2)))
        assertNull(persisted.clock(GuestTrial.Time(11_700,50,-1)))
        assertFalse(record.copy(until=record.wall+PlayOfflineLease.WINDOW+1).valid())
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
