package fi.vladi.tarkastussite

import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.json.*

/** Personal backup storage. Never put full Site databases into the shared TEP workspace. */
internal object PrivateDriveBackup {
    const val LIMIT=540L*1024*1024
    private const val MARKER="site-private-backups.json"
    private const val META_LIMIT=4096
    private val idPattern=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    data class Ref(val id:String,val createdAt:String,val bytes:Long,val sha256:String)
    private fun json(raw:ByteArray)=fi.vladi.tarkastussite.tep.StrictJson.objectOf(raw)
    private fun JsonObject.string(key:String)=getValue(key).jsonPrimitive.let{require(it.isString);it.content}
    private fun digest(file:File)=file.inputStream().use{DiaryPhotoCodec.digest(it)}
    fun check(t:WorkspaceTransport,initialize:Boolean=false):String{
        val names=t.names(t.root)
        if(MARKER !in names){
            require(initialize && names.isEmpty()){"Select an empty private folder"}
            t.create(t.root,MARKER,"application/json",buildJsonObject{
                put("format","TarkastusSitePrivateBackups");put("version",1)
            }.toString().toByteArray(Charsets.UTF_8))
        }
        require("workspace.json" !in t.names(t.root)){"Shared workspace is not a private backup folder"}
        val marker=json(t.read(t.root,MARKER,META_LIMIT))
        require(marker.string("format")=="TarkastusSitePrivateBackups" && marker.getValue("version").jsonPrimitive.int==1)
        return t.directory(t.root,"Backups")
    }
    private fun decode(raw:ByteArray,id:String):Ref{
        require(idPattern.matches(id))
        val data=json(raw)
        require(data.string("format")=="TarkastusSiteBackupCommit" && data.getValue("version").jsonPrimitive.int==1)
        require(data.string("id")==id && data.string("path")==id+".zip")
        val created=data.string("createdAt");Instant.parse(created)
        val n=data.getValue("bytes").jsonPrimitive.long
        val hash=data.string("sha256")
        require(n in 1..LIMIT && hash.matches(Regex("[0-9a-f]{64}")))
        return Ref(id,created,n,hash)
    }
    fun list(t:WorkspaceTransport):List<Ref>{
        val dir=check(t)
        val names=t.names(dir).toSet()
        return names.filter{it.endsWith(".json") && idPattern.matches(it.removeSuffix(".json"))}
            .mapNotNull{n->
                val id=n.removeSuffix(".json")
                if(id+".zip" !in names)null else runCatching{decode(t.read(dir,n,META_LIMIT),id)}.getOrNull()
            }.sortedWith(compareByDescending<Ref>{Instant.parse(it.createdAt)}.thenByDescending{it.id})
    }
    fun publish(t:SafWorkspace,source:File,cache:File,allowed:()->Boolean):Ref{
        check(allowed());require(source.length() in 1..LIMIT)
        val dir=check(t);val id=UUID.randomUUID().toString()
        val ref=Ref(id,Instant.now().toString(),source.length(),digest(source))
        t.createFile(dir,id+".zip","application/zip",source)
        val verify=File.createTempFile("site-verify-",".zip",cache)
        try{
            check(allowed())
            require(t.readFile(dir,id+".zip",verify,ref.bytes)==ref.bytes && digest(verify)==ref.sha256)
            check(allowed())
            val raw=buildJsonObject{
                put("format","TarkastusSiteBackupCommit");put("version",1);put("id",id)
                put("createdAt",ref.createdAt);put("path",id+".zip");put("bytes",ref.bytes);put("sha256",ref.sha256)
            }.toString().toByteArray(Charsets.UTF_8)
            t.create(dir,id+".json","application/json",raw)
            require(decode(t.read(dir,id+".json",META_LIMIT),id)==ref)
            return ref
        }finally{verify.delete()}
    }
    fun fetch(t:SafWorkspace,ref:Ref,target:File,allowed:()->Boolean){
        check(allowed());val dir=check(t)
        require(decode(t.read(dir,ref.id+".json",META_LIMIT),ref.id)==ref)
        try{
            require(t.readFile(dir,ref.id+".zip",target,ref.bytes)==ref.bytes && digest(target)==ref.sha256)
            check(allowed())
        }catch(e:Throwable){target.delete();throw e}
    }
}
