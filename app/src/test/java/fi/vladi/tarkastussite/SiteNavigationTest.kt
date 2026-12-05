package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test

class SiteNavigationTest {
    @Test fun managementOnlyInSettings(){
        assertEquals(setOf(0,1,2,4,5),SiteNavigation.managementGroup.modules.map{it.id}.toSet())
        assertTrue(SiteNavigation.homeGroups.none{it.label==274||it.label==278})
        assertTrue(SiteNavigation.quickGroups.none{it.label==274})
        assertEquals((0..13).toSet(),(SiteNavigation.quickGroups+SiteNavigation.managementGroup).flatMap{it.modules}.map{it.id}.toSet())
    }
    @Test fun allModulesReachable(){
        val ids=SiteNavigation.groups.flatMap{it.modules}.map{it.id}
        assertEquals(14,ids.size);assertEquals((0..13).toSet(),ids.toSet())
        assertEquals((0..14).toSet(),SiteNavigation.screens)
        assertFalse(SiteNavigation.wide(839));assertTrue(SiteNavigation.wide(840))
        for(lang in Labels.names.keys)for(group in SiteNavigation.groups){
            assertTrue(Labels.text(lang,group.label).isNotBlank())
            group.modules.forEach{assertTrue(Labels.text(lang,it.label).isNotBlank())}
        }
    }
}
