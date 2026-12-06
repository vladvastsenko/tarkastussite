package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test
class PdfProfileTest {
    @Test fun optInAndLayout(){
        assertEquals("",PdfProfile.select("private",false))
        assertEquals("value",PdfProfile.select(" value ",true))
        assertEquals(779f,PdfProfile().bodyBottom,0f)
        assertEquals(700f,PdfProfile(signature="image").bodyBottom,0f)
        assertEquals(6,PdfProfile.keys.size)
    }
    @Test fun contactValidation(){
        assertTrue(ContactLabels.complete())
        assertTrue(SiteProfile.validPhone("+358 40 123 4567"));assertTrue(SiteProfile.validPhone(""))
        assertFalse(SiteProfile.validPhone("no number"));assertFalse(SiteProfile.validPhone("123\n456"))
        assertTrue(SiteProfile.validEmail("contact@example.com"));assertTrue(SiteProfile.validEmail(""))
        assertFalse(SiteProfile.validEmail("a@@b"));assertFalse(SiteProfile.validEmail("a b@c"))
    }
    @Test fun allProfileLabels(){
        assertTrue(Labels.complete())
        for(lang in Labels.names.keys)for(key in 332..344)assertTrue(Labels.text(lang,key).isNotBlank())
    }
}
