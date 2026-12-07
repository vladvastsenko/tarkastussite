package fi.vladi.tarkastussite

import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipFile
import kotlinx.serialization.json.*

/** Personal backup storage. Never put full Site databases into the shared TEP workspace. */
internal object PrivateDriveBackup {
    const val LIMIT=540L*1024*1024
    private const val MARKER="site-private-backups.json"
    private const val META_LIMIT=4096
    private val idPattern=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    data class Ref(val id:String,val createdAt:String,val bytes:Long,val sha256:String,val encrypted:Boolean=false){
        val filename:String get()=id+if(encrypted)".tsbackup" else ".zip"
    }
    private fun json(raw:ByteArray)=fi.vladi.tarkastussite.tep.StrictJson.objectOf(raw)
    private fun JsonObject.string(key:String)=getValue(key).jsonPrimitive.let{require(it.isString);it.content}
    private fun digest(file:File)=file.inputStream().use{DiaryPhotoCodec.digest(it)}
    /** Selection must not write to Drive. Initialize storage only when saving a backup. */
    fun validateSelection(t:WorkspaceTransport) {
        markerPresent(t)
    }
    private fun markerPresent(t:WorkspaceTransport):Boolean{
        val names=t.names(t.root)
        require("workspace.json" !in names && "_TEP" !in names && "TarkastusSite_Workspace" !in names){
            "Shared workspace is not a private backup folder"
        }
        if(MARKER !in names){
            require(names.isEmpty()){"Select an empty private folder"}
            return false
        }
        val marker=json(t.read(t.root,MARKER,META_LIMIT))
        require(marker.string("format")=="TarkastusSitePrivateBackups" && marker.getValue("version").jsonPrimitive.int==1)
        return true
    }
    fun check(t:WorkspaceTransport,initialize:Boolean=false):String{
        if(!markerPresent(t)){
            require(initialize)
            t.create(t.root,MARKER,"application/json",buildJsonObject{
                put("format","TarkastusSitePrivateBackups");put("version",1)
            }.toString().toByteArray(Charsets.UTF_8))
            require(markerPresent(t))
        }
        return t.directory(t.root,"Backups")
    }
    private fun decode(raw:ByteArray,id:String):Ref{
        require(idPattern.matches(id))
        val data=json(raw)
        val version=data.getValue("version").jsonPrimitive.int
        require(data.string("format")=="TarkastusSiteBackupCommit" && version in 1..2)
        val encrypted=version==2
        require(data.string("id")==id && data.string("path")==id+(if(encrypted)".tsbackup" else ".zip"))
        val created=data.string("createdAt");Instant.parse(created)
        val n=data.getValue("bytes").jsonPrimitive.long
        val hash=data.string("sha256")
        require(n in 1..LIMIT && hash.matches(Regex("[0-9a-f]{64}")))
        return Ref(id,created,n,hash,encrypted)
    }
    fun list(t:WorkspaceTransport):List<Ref>{
        if(!markerPresent(t) || "Backups" !in t.names(t.root))return emptyList()
        val dir=t.directory(t.root,"Backups")
        val names=t.names(dir).toSet()
        return names.filter{it.endsWith(".json") && idPattern.matches(it.removeSuffix(".json"))}
            .mapNotNull{n->
                val id=n.removeSuffix(".json")
                runCatching{decode(t.read(dir,n,META_LIMIT),id)}.getOrNull()?.takeIf{it.filename in names}
            }.sortedWith(compareByDescending<Ref>{Instant.parse(it.createdAt)}.thenByDescending{it.id})
    }
    fun publish(t:PrivateBackupTransport,source:File,cache:File,allowed:()->Boolean):Ref{
        check(allowed())
        require(source.length() in 1..LIMIT && !BackupEncryption.isEncrypted(source))
        ZipFile(source).use { zip ->
            require(zip.getEntry("data.bin")?.isDirectory == false && zip.getEntry("manifest.json")?.isDirectory == false)
        }
        check(allowed())
        val dir=check(t,true);val id=UUID.randomUUID().toString()
        val ref=Ref(id,Instant.now().toString(),source.length(),digest(source))
        check(allowed())
        t.createFile(dir,ref.filename,"application/zip",source)
        val verify=File.createTempFile("site-verify-",".zip",cache)
        try{
            check(allowed())
            require(t.readFile(dir,ref.filename,verify,ref.bytes)==ref.bytes && digest(verify)==ref.sha256)
            check(allowed())
            val raw=buildJsonObject{
                put("format","TarkastusSiteBackupCommit");put("version",1);put("id",id)
                put("createdAt",ref.createdAt);put("path",ref.filename);put("bytes",ref.bytes);put("sha256",ref.sha256)
            }.toString().toByteArray(Charsets.UTF_8)
            t.create(dir,id+".json","application/json",raw)
            require(decode(t.read(dir,id+".json",META_LIMIT),id)==ref)
            return ref
        }finally{verify.delete()}
    }
    fun fetch(t:PrivateBackupTransport,ref:Ref,target:File,allowed:()->Boolean){
        check(allowed());val dir=check(t)
        require(decode(t.read(dir,ref.id+".json",META_LIMIT),ref.id)==ref)
        try{
            require(t.readFile(dir,ref.filename,target,ref.bytes)==ref.bytes && digest(target)==ref.sha256 && BackupEncryption.isEncrypted(target)==ref.encrypted)
            check(allowed())
        }catch(e:Throwable){target.delete();throw e}
    }
}
