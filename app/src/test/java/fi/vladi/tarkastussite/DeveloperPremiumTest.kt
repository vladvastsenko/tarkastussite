package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test

class DeveloperPremiumTest {
    @Test fun onlyPrivateBuildCanUseOrToggleDeveloperTier(){
        var choice=false
        val selection=DeveloperPremium.Selection({choice}){choice=it;true}
        assertFalse(selection.premium(false))
        assertFalse(selection.select(false,true))
        assertTrue(selection.premium(true))
        assertTrue(selection.select(true,true))
        assertTrue(selection.free(true))
        assertFalse(selection.premium(true))
        assertFalse(siteOfflineEntitled(selection.free(true),false,true))
        assertTrue(selection.select(true,false))
        assertTrue(selection.premium(true))
    }
}
