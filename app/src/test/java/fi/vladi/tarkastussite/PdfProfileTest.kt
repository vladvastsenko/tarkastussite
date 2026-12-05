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
    @Test fun allProfileLabels(){
        assertTrue(Labels.complete())
        for(lang in Labels.names.keys)for(key in 332..341)assertTrue(Labels.text(lang,key).isNotBlank())
    }
}
