package fi.vladi.tarkastussite.tep

import kotlinx.serialization.json.*
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipInputStream

/** Bounded validation only: no extraction, network access or local database writes. */
object Tep {
    private val json = Json { ignoreUnknownKeys = true }
    private val versionPattern = Regex("[0-9]{1,6}\\.[0-9]{1,6}")
    private val idPattern = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.let { require(it.isString); it.content }
    private fun uuid(value: String) { require(idPattern.matches(value)); UUID.fromString(value) }
    private fun version(value: String): Pair<Int,Int> {
        require(versionPattern.matches(value))
        return value.split('.').map(String::toInt).let { it[0] to it[1] }
    }
    private fun text(bytes: ByteArray): String = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    private fun obj(bytes: ByteArray) = json.parseToJsonElement(text(bytes)).jsonObject
    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    fun validPath(path: String): Boolean = path.isNotBlank() && path.length <= 512 && path.split('/').all { it.isNotBlank() && it != "." && it != ".." } && path.none { it == '\\' || it == ':' || it.code < 32 }

    fun record(value: JsonObject, workspace: String): JsonObject {
        require(version(value.string("schemaVersion")).first == 1)
        uuid(value.string("entityId")); uuid(value.string("revisionId")); uuid(value.string("authorDeviceId")); uuid(value.string("workspaceId"))
        require(value.string("workspaceId") == workspace)
        val project = value["projectId"]
        if (project != null && project != JsonNull) uuid(value.string("projectId"))
        require(value.string("entityType").isNotBlank())
        require(value.string("sourceApp").isNotBlank() && value.string("sourceAppVersion").isNotBlank())
        val created = Instant.parse(value.string("createdAt"))
        require(!Instant.parse(value.string("modifiedAt")).isBefore(created))
        require(value.getValue("revision").jsonPrimitive.long > 0)
        val parents = value.getValue("parents").jsonArray.map { it.jsonPrimitive.content.also(::uuid) }
        require(parents.distinct().size == parents.size && value.string("revisionId") !in parents)
        require(value.string("status").isNotBlank())
        value.getValue("payload").jsonObject
        // Preserve the original JsonObject, including fields unknown to this reader.
        return value
    }

    data class Package(val manifest: JsonObject, val records: List<JsonObject>)

    /** Prototype budget: 64 MiB total, 16 MiB per entry, 1024 entries. */
    fun read(input: InputStream): Package {
        val entries = linkedMapOf<String,ByteArray>()
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory && validPath(entry.name) && entry.name !in entries && entries.size < 1024)
                val data = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 64L*1024*1024 && data.size()+count <= 16*1024*1024)
                    data.write(buffer,0,count)
                }
                zip.closeEntry()
                entries[entry.name] = data.toByteArray()
            }
        }
        val manifest = obj(requireNotNull(entries.remove("manifest.json")))
        require(manifest.string("protocol") == "TEP")
        require(version(manifest.string("formatVersion")).first == 1)
        require(version(manifest.string("minReaderVersion")) == (1 to 0))
        require(manifest.getValue("requiredFeatures").jsonArray.isEmpty())
        val workspace = manifest.string("workspaceId")
        uuid(workspace); uuid(manifest.string("packageId"))
        Instant.parse(manifest.string("createdAt"))
        require(manifest.string("sourceApp").isNotBlank() && manifest.string("sourceAppVersion").isNotBlank())
        val checked = mutableSetOf<String>()
        val records = mutableListOf<JsonObject>()
        for (item in manifest.getValue("entries").jsonArray) {
            val meta = item.jsonObject
            val path = meta.string("path")
            require(validPath(path) && checked.add(path))
            val data = requireNotNull(entries[path])
            require(meta.getValue("bytes").jsonPrimitive.long == data.size.toLong())
            require(meta.string("sha256") == sha256(data))
            val mime = meta.string("mimeType")
            require(mime.isNotBlank())
            if (path.startsWith("records/")) {
                require(mime == "application/json")
                records.add(record(obj(data),workspace))
            }
        }
        require(checked == entries.keys)
        require(records.map { it.string("revisionId") }.distinct().size == records.size)
        return Package(manifest,records)
    }
}
