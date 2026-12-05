package fi.vladi.tarkastussite.tep

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StrictJsonTest {
    @Test fun ambiguousAndDeepJsonRejected(){
        for(s in listOf("""{"x":1,"x":2}""","""{"x":{"a":1,"\u0061":2}}""",
            """{"x":NaN}""","""{"x":01}""","""{"x":1,}""","""{"x":1}{}""",
            """{"x":"""+ "[".repeat(40)+"0"+"]".repeat(40)+"}")){
            assertTrue(s,runCatching{StrictJson.objectOf(s.toByteArray())}.isFailure)
        }
        assertTrue(runCatching{StrictJson.objectOf(byteArrayOf(123,34,-1,34,58,48,125))}.isFailure)
        assertEquals(2,StrictJson.objectOf("""{"x":{"a":1},"y":{"a":2}}""".toByteArray()).size)
    }
    private fun zip(name:String,bytes:ByteArray):ByteArray{
        val out=ByteArrayOutputStream()
        ZipOutputStream(out).use{z->z.putNextEntry(ZipEntry(name));z.write(bytes);z.closeEntry()}
        return out.toByteArray()
    }
    @Test fun limitsApplyBeforeManifestParsing(){
        val big=zip("records/large.json",ByteArray(65537))
        val limit=Tep.Limits(totalBytes=100000,entryBytes=65536,manifestBytes=4096,entries=10,recordsOnly=true)
        assertTrue(runCatching{Tep.read(ByteArrayInputStream(big),limit)}.isFailure)
        assertTrue(runCatching{Tep.read(ByteArrayInputStream(zip("attachment.pdf",ByteArray(10))),limit)}.isFailure)
        assertTrue(runCatching{Tep.read(ByteArrayInputStream(zip("manifest.json",ByteArray(4097))),limit)}.isFailure)
        assertTrue(runCatching{Tep.read(ByteArrayInputStream(big),limit.copy(compressedBytes=20))}.isFailure)
    }
}
