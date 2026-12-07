package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test
class PdfProfileTest {
    @Test fun optInAndLayout(){
        assertEquals("",PdfProfile.select("private",false))
        assertEquals("value",PdfProfile.select(" value ",true))
        assertEquals(779f,PdfProfile().bodyBottom,0f)
        assertEquals(731f,PdfProfile(signature="image").bodyBottom,0f)
        assertTrue(PdfLayoutLabels.complete())
        assertEquals(4,PdfLayoutOptions.count(null))
        assertEquals(9,PdfLayoutOptions.count("9"))
        assertEquals(4,PdfLayoutOptions.count("99"))
        val first=PdfLayoutOptions.Placement(pages="first")
        val last=PdfLayoutOptions.Placement(pages="last")
        val ends=PdfLayoutOptions.Placement(pages="ends")
        assertTrue(first.visible(1,3));assertFalse(first.visible(3,3))
        assertTrue(last.visible(3,3));assertFalse(last.visible(1,3))
        assertTrue(ends.visible(1,1));assertFalse(ends.visible(2,3))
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
