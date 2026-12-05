package fi.vladi.tarkastussite.tep
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream

class TepWriterTest {
    @Test fun exactByteRoundTrip() {
        val c=requireNotNull(javaClass.getResourceAsStream("/stage-a/client.json")).use{it.readBytes()}
        val p=requireNotNull(javaClass.getResourceAsStream("/stage-a/project.json")).use{it.readBytes()}
        val out=ByteArrayOutputStream()
        Tep.write(out,"e7121f0e-6fe3-502a-8878-77e700d01d02","site","0.1.0",listOf(c,p))
        val pack=Tep.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(2,pack.records.size)
        assertArrayEquals(c,pack.recordBytes.getValue("12f1f99d-49e4-5001-a2a0-6ec1caaebd39"))
        assertArrayEquals(p,pack.recordBytes.getValue("59794284-d06c-5b0b-b171-cb8d0469b25f"))
    }
}
