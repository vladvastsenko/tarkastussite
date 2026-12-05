package fi.vladi.tarkastussite.tep

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TepTest {
    private val workspace = "e7121f0e-6fe3-502a-8878-77e700d01d02"
    private val client = """{"authorDeviceId":"17a2463e-26ec-5d9f-a78d-d19e0ccd0580","createdAt":"2026-12-05T07:00:00Z","entityId":"e28a8003-0798-5746-927c-b5d2a122a61e","entityType":"client","modifiedAt":"2026-12-05T07:00:00Z","parents":[],"payload":{"country":"FI","name":"Demo Oy"},"projectId":null,"revision":1,"revisionId":"12f1f99d-49e4-5001-a2a0-6ec1caaebd39","schemaVersion":"1.0","sourceApp":"site","sourceAppVersion":"0.1.0-demo","status":"active","workspaceId":"$workspace","futureField":{"keep":true}}"""
    private fun zip(hash: String = Tep.sha256(client.toByteArray()), path: String = "records/client.json", feature: String = "[]"): ByteArray {
        val manifest = """{"protocol":"TEP","formatVersion":"1.0","minReaderVersion":"1.0","packageId":"03700223-7903-5c2e-9bd7-eb13d9edf235","workspaceId":"$workspace","sourceApp":"site","sourceAppVersion":"0.1.0-demo","createdAt":"2026-12-05T07:00:00Z","requiredFeatures":$feature,"entries":[{"path":"$path","bytes":${client.toByteArray().size},"mimeType":"application/json","sha256":"$hash"}]}"""
        val output=ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            for ((name, value) in listOf("manifest.json" to manifest, path to client)) {
                zip.putNextEntry(ZipEntry(name)); zip.write(value.toByteArray()); zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
    @Test fun acceptsAndPreservesUnknownField() {
        val value = Tep.read(ByteArrayInputStream(zip()))
        assertEquals(1,value.records.size)
        assertTrue(value.records.single().getValue("futureField").jsonObject.getValue("keep").jsonPrimitive.boolean)
    }
    @Test(expected=IllegalArgumentException::class) fun rejectsWrongHash() { Tep.read(ByteArrayInputStream(zip(hash="0".repeat(64)))) }
    @Test(expected=IllegalArgumentException::class) fun rejectsTraversal() { Tep.read(ByteArrayInputStream(zip(path="../client.json"))) }
    @Test(expected=IllegalArgumentException::class) fun rejectsUnknownFeature() { Tep.read(ByteArrayInputStream(zip(feature="""["unknown"]"""))) }
    @Test fun hashesKnownBytes() { assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",Tep.sha256("abc".toByteArray())) }
    @Test fun parsesStageAFixture() {
        val value = javaClass.getResourceAsStream("/stage-a-example.zip")
        if (value != null) assertEquals(2,Tep.read(value).records.size)
        else {
            // The checked-in text fixture is byte-for-byte identical to Stage A.
            val manifest = requireNotNull(javaClass.getResourceAsStream("/stage-a/manifest.json")).readBytes()
            val c = requireNotNull(javaClass.getResourceAsStream("/stage-a/client.json")).readBytes()
            val p = requireNotNull(javaClass.getResourceAsStream("/stage-a/project.json")).readBytes()
            val output = ByteArrayOutputStream()
            ZipOutputStream(output).use { z -> listOf("manifest.json" to manifest,"records/client.json" to c,"records/project.json" to p).forEach { (name,data) -> z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() } }
            assertEquals(2,Tep.read(ByteArrayInputStream(output.toByteArray())).records.size)
        }
    }
}
