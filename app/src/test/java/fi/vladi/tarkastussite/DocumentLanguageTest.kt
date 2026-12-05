package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class DocumentLanguageTest {
    @Test fun defaultFollowsInterfaceUntilExplicitlySelected(){
        assertEquals("fi",SiteProfile.documentLanguage(null,"fi"))
        assertEquals("ru",SiteProfile.documentLanguage("ru","fi"))
        assertEquals("et",SiteProfile.documentLanguage("invalid","et"))
        assertEquals("en",SiteProfile.documentLanguage(null,"invalid"))
        for(code in Labels.names.keys)assertEquals(code,SiteProfile.documentLanguage(code,"en"))
    }
}
