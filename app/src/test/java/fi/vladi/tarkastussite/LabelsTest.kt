package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test
class LabelsTest {
    @Test fun allLanguagesHaveAllLabels() { assertTrue(Labels.complete()); assertEquals(25, Labels.names.size) }
    @Test fun explicitEntryActions(){
        assertEquals("Добавить сотрудника",Labels.text("ru",327))
        assertEquals("Lisää työntekijä",Labels.text("fi",327))
        for(lang in Labels.names.keys)for(key in 327..330)assertTrue(Labels.text(lang,key).isNotBlank())
    }
    @Test fun finnishAndEstonian() { assertEquals("Asiakkaat", Labels.text("fi",0)); assertEquals("Objektid",Labels.text("et",1)) }
}
