package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class SiteProfileTest {
    @Test fun firstLaunchAndLegacy(){
        assertFalse(SiteProfile.onboarded(false,false))
        assertTrue(SiteProfile.onboarded(true,false))
        assertTrue(SiteProfile.onboarded(false,true))
        assertEquals(2500L,SiteProfile.GREETING_MS)
    }
    @Test fun phoneLanguageIsOnlySuggestedForNewUsers() {
        for (locale in Labels.names.keys) {
            assertEquals(locale, SiteProfile.startupLanguage(null, false, locale))
        }
        assertEquals("nb", SiteProfile.startupLanguage(null, false, "no"))
        assertEquals("en", SiteProfile.startupLanguage(null, false, "ja"))
        assertEquals("en", SiteProfile.startupLanguage(null, false, ""))
        assertEquals("ru", SiteProfile.startupLanguage("ru", false, "fi"))
        assertEquals("ru", SiteProfile.startupLanguage("ru", true, "de"))
        assertEquals("en", SiteProfile.startupLanguage(null, true, "fi"))
    }
    @Test fun localizedTimeAndFirstName(){
        assertEquals("Доброе утро, Иван",SiteProfile.greeting("ru",5," Иван "))
        assertEquals("Доброе утро",SiteProfile.greeting("ru",11,""))
        assertEquals("Добрый день, Иван",SiteProfile.greeting("ru",12,"Иван"))
        assertEquals("Добрый день",SiteProfile.greeting("ru",17,""))
        assertEquals("Добрый вечер, Иван",SiteProfile.greeting("ru",18,"Иван"))
        assertEquals("Добрый вечер",SiteProfile.greeting("ru",0,""))
        for(lang in Labels.names.keys)for(h in listOf(6,14,20)){
            assertTrue(SiteProfile.greeting(lang,h,"Anna").endsWith(", Anna"))
            assertFalse(SiteProfile.greeting(lang,h,"").endsWith(", "))
        }
        assertFalse(SiteProfile.validName("bad\nname"))
        assertFalse(SiteProfile.validName("a".repeat(101)))
        assertTrue(SiteProfile.validName("Анна-Мария"))
        assertTrue(SiteProfile.validName(""))
    }
}
