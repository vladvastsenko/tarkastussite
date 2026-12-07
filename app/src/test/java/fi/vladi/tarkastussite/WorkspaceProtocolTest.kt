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
    @Test fun secondDeviceJoinsTheSameWorkspaceFromTheFolderAlone(){
        val t=Memory()
        assertEquals(WorkspaceProtocol.Connection(id,false),WorkspaceProtocol.connect(t,id){true})
        val published=WorkspaceProtocol.publish(t,id,packageBytes())
        val second=WorkspaceProtocol.connect(t,UUID.randomUUID().toString()){true}
        assertEquals(WorkspaceProtocol.Connection(id,false),second)
        assertEquals(listOf(published),WorkspaceProtocol.list(WorkspaceProtocol.transport(t,second.scoped),second.id))
    }
    @Test fun rejectsSwitchThatWouldRelinkExistingLocalRevisions(){
        val t=Memory()
        WorkspaceProtocol.connect(t,id){true}
        val snapshot=t.files.toMap()
        val localId=UUID.randomUUID().toString()
        assertTrue(runCatching{WorkspaceProtocol.connect(t,localId){it==localId}}.isFailure)
        assertEquals(snapshot,t.files)
    }
    @Test fun selectNonemptyFolderDoesNotPrepareExchangeOrTouchExistingPdf(){
        val t=Memory()
        t.create(t.root,"previous.pdf","application/pdf",byteArrayOf(1,2))
        val before=t.files.toMap()
        val noWrites=object:WorkspaceTransport by t {
            override fun directory(parent:String,name:String):String=error("Unexpected directory creation")
            override fun create(folder:String,name:String,mime:String,bytes:ByteArray)=error("Unexpected write")
        }
        WorkspaceProtocol.validateSelection(noWrites)
        assertNull(WorkspaceProtocol.existing(noWrites))
        assertEquals(before,t.files)
        assertEquals(setOf(t.root),t.dirs)
        val first=WorkspaceProtocol.connect(t,id){true}
        assertEquals(WorkspaceProtocol.Connection(id,true),first)
        val second=WorkspaceProtocol.existing(noWrites)
        assertEquals(first,second)
        assertArrayEquals(byteArrayOf(1,2),t.files.getValue("root/previous.pdf"))
    }
    @Test fun rejectPrivateSelectionEvenBeforeAnyExchange(){
        val t=Memory()
        t.create(t.root,"site-private-backups.json","application/json",byteArrayOf(1))
        assertThrows(IllegalArgumentException::class.java){WorkspaceProtocol.validateSelection(t)}
        assertEquals(listOf("site-private-backups.json"),t.names(t.root))
    }
    @Test fun ordinaryFolderKeepsOtherAppsFilesOutsideDedicatedSiteFolder(){
        val t=Memory()
        t.directory(t.root,"TarkastusCloud_Sync")
        t.directory(t.root,"TarkastusPro_Sync")
        t.create(t.root,"unrelated.pdf","application/pdf",byteArrayOf(1))
        val first=WorkspaceProtocol.connect(t,id){true}
        val transport=WorkspaceProtocol.transport(t,first.scoped)
        val published=WorkspaceProtocol.publish(transport,id,packageBytes())
        assertEquals(setOf("TarkastusCloud_Sync","TarkastusPro_Sync","unrelated.pdf","TarkastusSite_Workspace"),t.names(t.root).toSet())
        val second=WorkspaceProtocol.connect(t,null){true}
        assertEquals(WorkspaceProtocol.Connection(id,true),second)
        assertEquals(listOf(published),WorkspaceProtocol.list(WorkspaceProtocol.transport(t,second.scoped),second.id))
    }
    @Test fun privateOrForeignMarkedFoldersNeverBecomeShared(){
        val t=Memory()
        t.create(t.root,"site-private-backups.json","application/json",byteArrayOf(1))
        assertTrue(runCatching{WorkspaceProtocol.connect(t,id){true}}.isFailure)
        assertEquals(listOf("site-private-backups.json"),t.names(t.root))
        val foreign=Memory()
        foreign.create(foreign.root,"workspace.json","application/json","{}".toByteArray())
        assertTrue(runCatching{WorkspaceProtocol.connect(foreign,id){true}}.isFailure)
        assertEquals(listOf("workspace.json"),foreign.names(foreign.root))
    }
    @Test fun folderOverlapMatchesProviderPathsNotSiblings(){
        assertTrue(WorkspaceAccess.idsOverlap("primary:","primary:Documents/Private"))
        assertTrue(WorkspaceAccess.idsOverlap("primary:Documents","primary:Documents/Private"))
        assertTrue(WorkspaceAccess.idsOverlap("primary:Documents/Private","primary:Documents"))
        assertFalse(WorkspaceAccess.idsOverlap("primary:Documents","primary:DocumentsOld/Private"))
        assertFalse(WorkspaceAccess.idsOverlap("primary:Documents/Private","primary:Documents/Shared"))
    }
}
