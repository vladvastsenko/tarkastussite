package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import kotlinx.serialization.json.*

class PrivateDriveBackupTest {
    private class Memory:WorkspaceTransport {
        override val root="root"
        val files=mutableMapOf<String,ByteArray>()
        val dirs=mutableSetOf(root)
        override fun names(folder:String)=(files.keys+dirs).filter{it.startsWith(folder+"/") && '/' !in it.removePrefix(folder+"/")}.map{it.substringAfterLast('/')}.distinct()
        override fun directory(parent:String,name:String)=(parent+"/"+name).also{dirs.add(it)}
        override fun read(folder:String,name:String,limit:Int)=files.getValue(folder+"/"+name).also{require(it.size<=limit)}
        override fun create(folder:String,name:String,mime:String,bytes:ByteArray){require(name !in names(folder));files[folder+"/"+name]=bytes.copyOf()}
    }
    private fun descriptor(id:String,created:String,bytes:Long=10)=buildJsonObject{
        put("format","TarkastusSiteBackupCommit");put("version",1);put("id",id)
        put("createdAt",created);put("path",id+".zip");put("bytes",bytes);put("sha256","a".repeat(64))
    }.toString().toByteArray()
    @Test fun rejectsSharedOrUnrelatedFolders(){
        val shared=Memory()
        WorkspaceProtocol.check(shared,UUID.randomUUID().toString(),true)
        assertTrue(runCatching{PrivateDriveBackup.check(shared,true)}.isFailure)
        val unrelated=Memory()
        unrelated.create(unrelated.root,"other.txt","text/plain",byteArrayOf(1))
        assertTrue(runCatching{PrivateDriveBackup.check(unrelated,true)}.isFailure)
        assertEquals(listOf("other.txt"),unrelated.names(unrelated.root))
    }
    @Test fun onlyCompletedVersionsAreListedNewestFirst(){
        val t=Memory()
        val dir=PrivateDriveBackup.check(t,true)
        val first=UUID.randomUUID().toString()
        val second=UUID.randomUUID().toString()
        val unfinished=UUID.randomUUID().toString()
        val invalid=UUID.randomUUID().toString()
        t.create(dir,unfinished+".zip","application/zip",byteArrayOf(1))
        assertTrue(PrivateDriveBackup.list(t).isEmpty())
        for((id,date) in listOf(first to "2026-12-01T10:00:00Z",second to "2026-12-02T10:00:00Z")){
            t.create(dir,id+".zip","application/zip",ByteArray(10))
            t.create(dir,id+".json","application/json",descriptor(id,date))
        }
        t.create(dir,invalid+".zip","application/zip",ByteArray(10))
        t.create(dir,invalid+".json","application/json",descriptor(invalid,"2026-12-03T10:00:00Z",PrivateDriveBackup.LIMIT+1))
        assertEquals(listOf(second,first),PrivateDriveBackup.list(t).map{it.id})
        t.files.remove(dir+"/"+second+".zip")
        assertEquals(listOf(first),PrivateDriveBackup.list(t).map{it.id})
    }
}
