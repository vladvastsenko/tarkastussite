package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test
class LabelsTest {
    @Test fun allLanguagesHaveAllLabels() { assertTrue(Labels.complete()); assertEquals(25, Labels.names.size) }
    @Test fun finnishAndEstonian() { assertEquals("Asiakkaat", Labels.text("fi",0)); assertEquals("Objektid",Labels.text("et",1)) }
}
