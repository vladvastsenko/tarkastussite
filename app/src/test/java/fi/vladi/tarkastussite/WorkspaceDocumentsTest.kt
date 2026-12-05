package fi.vladi.tarkastussite
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class WorkspaceDocumentsTest {
    private class Memory:WorkspaceTransport {
        override val root="root"
        val files=mutableMapOf<String,ByteArray>()
        val dirs=mutableSetOf(root)
        override fun names(folder:String)=(files.keys+dirs).filter{it.startsWith(folder+"/") && '/' !in it.removePrefix(folder+"/")}.map{it.substringAfterLast('/')}.distinct()
        override fun directory(parent:String,name:String)=(parent+"/"+name).also{dirs.add(it)}
        override fun read(folder:String,name:String,limit:Int)=files.getValue(folder+"/"+name).also{require(it.size<=limit)}
        override fun create(folder:String,name:String,mime:String,bytes:ByteArray){require(name !in names(folder));files[folder+"/"+name]=bytes.copyOf()}
    }
    @Test fun documentScopeAndCorruption() {
        val t=Memory();val w=UUID.randomUUID().toString();val p=UUID.randomUUID().toString()
        WorkspaceProtocol.check(t,w,true)
        // Header-only test fixture for transport, not a renderable PDF.
        val bytes="%PDF-1.4\nfixture".toByteArray()
        val plan=WorkspaceDocuments.publish(t,w,p,"plan","Floor plan",bytes)
        val report=WorkspaceDocuments.publish(t,w,p,"report","Report",bytes)
        val rows=WorkspaceDocuments.list(t,w,p)
        assertEquals(setOf(plan.id,report.id),rows.map{it.value.id}.toSet())
        assertTrue(WorkspaceDocuments.list(t,w,UUID.randomUUID().toString()).isEmpty())
        val ref=rows.first{it.value.id==plan.id}
        assertArrayEquals(bytes,WorkspaceDocuments.fetch(t,ref))
        t.files[ref.folder+"/"+plan.id+".pdf"]="corrupted".toByteArray()
        assertTrue(runCatching{WorkspaceDocuments.fetch(t,ref)}.isFailure)
        t.files.remove(ref.folder+"/"+plan.id+".json")
        assertEquals(listOf(report.id),WorkspaceDocuments.list(t,w,p).map{it.value.id})
        assertTrue(runCatching{WorkspaceDocuments.publish(t,w,p,"report","x",byteArrayOf(1))}.isFailure)
    }
}
