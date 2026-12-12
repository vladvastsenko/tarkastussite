package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test

class SiteNavigationTest {
    @Test fun homeContainsAllOperationalModulesWithoutSettings(){
        assertEquals(setOf(0,1,2,4,5,15,SiteNavigation.DEFECTS),SiteNavigation.homeGroups.first{it.label==274}.modules.map{it.id}.toSet())
        assertTrue(SiteNavigation.homeGroups.none{it.label==278})
        val ids=SiteNavigation.homeGroups.flatMap{it.modules}.map{it.id}
        assertEquals(16,ids.size)
        assertEquals(((0..13).toSet()-3)+setOf(15,16,SiteNavigation.DEFECTS),ids.toSet())
        assertFalse(SiteNavigation.showModuleSidebar(1000,3))
        assertTrue(SiteNavigation.showModuleSidebar(1000,SiteNavigation.HOME))
        assertFalse(SiteNavigation.showModuleSidebar(400,SiteNavigation.HOME))
    }
    @Test fun allModulesReachable(){
        val ids=SiteNavigation.groups.flatMap{it.modules}.map{it.id}
        assertEquals(17,ids.size);assertEquals((0..13).toSet()+setOf(15,16,SiteNavigation.DEFECTS),ids.toSet())
        assertEquals((0..17).toSet()+SiteNavigation.CREW_TIMERS,SiteNavigation.screens)
        assertFalse(SiteNavigation.CREW_TIMERS in ids)
        assertFalse(SiteNavigation.wide(839));assertTrue(SiteNavigation.wide(840))
        for(lang in Labels.names.keys)for(group in SiteNavigation.groups){
            assertTrue(Labels.text(lang,group.label).isNotBlank())
            group.modules.forEach{assertTrue(Labels.text(lang,it.label).isNotBlank())}
        }
    }
}
