package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.*

class PrivateDriveBackupTest {
    private class Memory:PrivateBackupTransport {
        override val root="root"
        val files=mutableMapOf<String,ByteArray>()
        val dirs=mutableSetOf(root)
        override fun names(folder:String)=(files.keys+dirs).filter{it.startsWith(folder+"/") && '/' !in it.removePrefix(folder+"/")}.map{it.substringAfterLast('/')}.distinct()
        override fun directory(parent:String,name:String)=(parent+"/"+name).also{dirs.add(it)}
        override fun read(folder:String,name:String,limit:Int)=files.getValue(folder+"/"+name).also{require(it.size<=limit)}
        override fun create(folder:String,name:String,mime:String,bytes:ByteArray){require(name !in names(folder));files[folder+"/"+name]=bytes.copyOf()}
        val mediaTypes=mutableMapOf<String,String>()
        var corruptReadback=false
        override fun createFile(folder:String,name:String,mime:String,source:File){
            create(folder,name,mime,source.readBytes())
            mediaTypes["$folder/$name"]=mime
        }
        override fun readFile(folder:String,name:String,target:File,limit:Long):Long{
            val data=files.getValue("$folder/$name").copyOf()
            require(data.size<=limit)
            if(corruptReadback) data[0]=(data[0].toInt() xor 1).toByte()
            target.writeBytes(data)
            return data.size.toLong()
        }

    }
    private fun writeFixture(dir:File):File=File(dir,"source.zip").apply{
        outputStream().use{output->
            ZipOutputStream(output).use{archive->
                for(name in listOf("data.bin","manifest.json")){
                    archive.putNextEntry(ZipEntry(name));archive.write(name.toByteArray());archive.closeEntry()
                }
            }
        }
    }

    @Test fun selectingAndListingFreshFolderDoesNotWriteUntilUpload(){
        val temp=kotlin.io.path.createTempDirectory("site-private-selection-test-").toFile()
        try{
            val t=Memory()
            PrivateDriveBackup.validateSelection(t)
            assertTrue(PrivateDriveBackup.list(t).isEmpty())
            assertEquals(setOf(t.root),t.dirs)
            assertTrue(t.files.isEmpty())
            val stored=PrivateDriveBackup.publish(t,writeFixture(temp),temp){true}
            PrivateDriveBackup.validateSelection(t)
            assertEquals(listOf(stored),PrivateDriveBackup.list(t))
        }finally{temp.deleteRecursively()}
    }

    @Test fun selectionAcceptsPartialValidSetupWithoutWritingOrConfusingSharedStorage(){
        val t=Memory()
        PrivateDriveBackup.check(t,true)
        t.dirs.remove("root/Backups")
        val existing=t.files.toMap()
        PrivateDriveBackup.validateSelection(t)
        assertTrue(PrivateDriveBackup.list(t).isEmpty())
        assertEquals(setOf(t.root),t.dirs)
        assertEquals(existing,t.files)
        t.directory(t.root,"TarkastusSite_Workspace")
        assertTrue(runCatching{PrivateDriveBackup.validateSelection(t)}.isFailure)
        assertEquals(existing,t.files)
    }

    @Test fun publishesOrdinaryZipAndRestoresWithoutPassword(){
        val temp=kotlin.io.path.createTempDirectory("site-private-test-").toFile()
        try{
            val t=Memory()
            val folder=PrivateDriveBackup.check(t,true)
            val source=writeFixture(temp)
            val ref=PrivateDriveBackup.publish(t,source,temp){true}
            assertFalse(ref.encrypted)
            assertTrue(ref.filename.endsWith(".zip"))
            assertEquals("application/zip",t.mediaTypes.getValue("$folder/${ref.filename}"))
            val committed=Json.parseToJsonElement(t.files.getValue("$folder/${ref.id}.json").decodeToString()).jsonObject
            assertEquals(1,committed.getValue("version").jsonPrimitive.int)
            assertEquals(listOf(ref),PrivateDriveBackup.list(t))
            val restored=File(temp,"restored.zip")
            PrivateDriveBackup.fetch(t,ref,restored){true}
            assertArrayEquals(source.readBytes(),restored.readBytes())
            ZipFile(restored).use{assertNotNull(it.getEntry("manifest.json"))}
        }finally{temp.deleteRecursively()}
    }

    @Test fun corruptedUploadNeverCreatesCommitAndCorruptedDownloadIsDiscarded(){
        val temp=kotlin.io.path.createTempDirectory("site-private-test-").toFile()
        try{
            val t=Memory()
            PrivateDriveBackup.check(t,true)
            val source=writeFixture(temp)
            val intact=PrivateDriveBackup.publish(t,source,temp){true}
            t.corruptReadback=true
            assertTrue(runCatching{PrivateDriveBackup.publish(t,source,temp){true}}.isFailure)
            assertEquals(listOf(intact),PrivateDriveBackup.list(t))
            val restored=File(temp,"restored.zip")
            assertTrue(runCatching{PrivateDriveBackup.fetch(t,intact,restored){true}}.isFailure)
            assertFalse(restored.exists())
            t.corruptReadback=false
            PrivateDriveBackup.fetch(t,intact,restored){true}
            assertArrayEquals(source.readBytes(),restored.readBytes())
            assertTrue(runCatching{PrivateDriveBackup.publish(t,source,temp){false}}.isFailure)
            assertEquals(listOf(intact),PrivateDriveBackup.list(t))
        }finally{temp.deleteRecursively()}
    }

    @Test fun oldEncryptedCopyCanStillBeDownloadedAndDecrypted(){
        val temp=kotlin.io.path.createTempDirectory("site-private-test-").toFile()
        val password="previous private copy".toCharArray()
        try{
            val t=Memory()
            val folder=PrivateDriveBackup.check(t,true)
            val source=writeFixture(temp)
            val encrypted=File(temp,"old.tsbackup")
            BackupEncryption.encrypt(source,encrypted,password)
            val id=UUID.randomUUID().toString()
            val digest=encrypted.inputStream().use{DiaryPhotoCodec.digest(it)}
            t.createFile(folder,id+".tsbackup","application/octet-stream",encrypted)
            t.create(folder,id+".json","application/json",descriptor(id,"2026-12-05T10:00:00Z",
                encrypted.length(),version=2,sha256=digest))
            val ref=PrivateDriveBackup.list(t).single()
            assertTrue(ref.encrypted)
            val downloaded=File(temp,"downloaded.tsbackup")
            PrivateDriveBackup.fetch(t,ref,downloaded){true}
            val restored=File(temp,"restored.zip")
            BackupEncryption.decrypt(downloaded,restored,password)
            assertArrayEquals(source.readBytes(),restored.readBytes())
            assertTrue(runCatching{PrivateDriveBackup.publish(t,downloaded,temp){true}}.isFailure)
            assertEquals(listOf(ref),PrivateDriveBackup.list(t))
        }finally{password.fill(' ');temp.deleteRecursively()}
    }

    private fun descriptor(id:String,created:String,bytes:Long=10,version:Int=1,path:String=id+(if(version==2)".tsbackup" else ".zip"),sha256:String="a".repeat(64))=buildJsonObject{
        put("format","TarkastusSiteBackupCommit");put("version",version);put("id",id)
        put("createdAt",created);put("path",path);put("bytes",bytes);put("sha256",sha256)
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
    @Test fun encryptedAndLegacyDescriptorsCoexistAndRejectMismatches(){
        val t=Memory()
        val dir=PrivateDriveBackup.check(t,true)
        val legacy=UUID.randomUUID().toString()
        val encrypted=UUID.randomUUID().toString()
        val mismatch=UUID.randomUUID().toString()
        val orphan=UUID.randomUUID().toString()
        val now="2026-12-05T10:00:00Z"
        t.create(dir,legacy+".zip","application/zip",ByteArray(10))
        t.create(dir,legacy+".json","application/json",descriptor(legacy,now))
        t.create(dir,encrypted+".tsbackup","application/octet-stream",ByteArray(10))
        t.create(dir,encrypted+".json","application/json",descriptor(encrypted,now,version=2))
        t.create(dir,mismatch+".zip","application/zip",ByteArray(10))
        t.create(dir,mismatch+".json","application/json",descriptor(mismatch,now,version=2,path=mismatch+".zip"))
        t.create(dir,orphan+".json","application/json",descriptor(orphan,now,version=2))
        val found=PrivateDriveBackup.list(t).associateBy{it.id}
        assertEquals(setOf(legacy,encrypted),found.keys)
        assertFalse(found.getValue(legacy).encrypted)
        assertTrue(found.getValue(encrypted).encrypted)
        assertEquals(encrypted+".tsbackup",found.getValue(encrypted).filename)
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
