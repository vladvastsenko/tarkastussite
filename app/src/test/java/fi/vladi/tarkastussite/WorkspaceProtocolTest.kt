package fi.vladi.tarkastussite
import fi.vladi.tarkastussite.tep.Tep
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class WorkspaceProtocolTest {
    private class Memory:WorkspaceTransport {
        override val root="root"
        val files=mutableMapOf<String,ByteArray>()
        val dirs=mutableSetOf(root)
        override fun names(folder:String)=(files.keys+dirs).filter{it.startsWith(folder+"/") && '/' !in it.removePrefix(folder+"/")}.map{it.substringAfterLast('/')}.distinct()
        override fun directory(parent:String,name:String)=(parent+"/"+name).also{dirs.add(it)}
        override fun read(folder:String,name:String,limit:Int)=files.getValue(folder+"/"+name).also{require(it.size<=limit)}
        override fun create(folder:String,name:String,mime:String,bytes:ByteArray){require(name !in names(folder));files[folder+"/"+name]=bytes.copyOf()}
    }
    private val id=UUID.randomUUID().toString()
    private fun packageBytes():ByteArray {
        val r=buildJsonObject{
            put("schemaVersion","1.0");put("entityType","client");put("entityId",UUID.randomUUID().toString());put("workspaceId",id)
            put("projectId",JsonNull);put("sourceApp","site");put("sourceAppVersion","0.1.0");put("authorDeviceId",UUID.randomUUID().toString())
            put("createdAt","2026-01-01T00:00:00Z");put("modifiedAt","2026-01-01T00:00:00Z");put("revision",1)
            put("revisionId",UUID.randomUUID().toString());put("parents",buildJsonArray{});put("status","active");put("payload",buildJsonObject{put("name","Test")})
        }
        val out=ByteArrayOutputStream();Tep.write(out,id,"site","0.1.0",listOf(r.toString().toByteArray()));return out.toByteArray()
    }
    @Test fun commitAndVerify(){
        val t=Memory();val f=WorkspaceProtocol.check(t,id,true);val bytes=packageBytes()
        t.create(f.packages,UUID.randomUUID().toString()+".zip","application/zip",bytes)
        assertTrue(WorkspaceProtocol.list(t,id).isEmpty())
        val published=WorkspaceProtocol.publish(t,id,bytes)
        assertEquals(listOf(published),WorkspaceProtocol.list(t,id))
        assertEquals(1,WorkspaceProtocol.fetch(t,id,published).records.size)
        assertTrue(runCatching{WorkspaceProtocol.publish(t,id,bytes)}.isFailure)
        t.files[f.packages+"/"+published.packageId+".zip"]=byteArrayOf(1,2,3)
        assertTrue(runCatching{WorkspaceProtocol.fetch(t,id,published)}.isFailure)
        assertTrue(runCatching{WorkspaceProtocol.check(t,UUID.randomUUID().toString(),true)}.isFailure)
    }
    @Test fun noInitializationOfNonemptyFolder(){
        val t=Memory();t.create(t.root,"existing.txt","text/plain",byteArrayOf(1))
        assertTrue(runCatching{WorkspaceProtocol.check(t,id,true)}.isFailure)
        assertEquals(listOf("existing.txt"),t.names(t.root))
    }
}
