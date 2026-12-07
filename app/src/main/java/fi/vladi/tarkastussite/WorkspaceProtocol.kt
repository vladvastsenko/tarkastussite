package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.tep.Tep
import kotlinx.serialization.json.*
import java.io.ByteArrayInputStream
import java.time.Instant

/** Manual publication over a non-transactional document provider. */
internal object WorkspaceProtocol {
    private const val MARKER="workspace.json"
    internal const val PRIVATE_MARKER="site-private-backups.json"
    private const val SITE_FOLDER="TarkastusSite_Workspace"
    data class Connection(val id:String,val scoped:Boolean)
    private fun scopeAt(t:WorkspaceTransport,rootId:String):WorkspaceTransport=object:WorkspaceTransport by t{
        override val root=rootId
    }
    /** Keep existing direct workspaces intact. In a nonempty ordinary folder, isolate Site files. */
    fun transport(t:WorkspaceTransport,scoped:Boolean):WorkspaceTransport {
        if(!scoped)return t
        return scopeAt(t,requireNotNull(t.existingDirectory(t.root,SITE_FOLDER)))
    }
    /** Selecting a directory grants access; it does not initialize project exchange. */
    fun validateSelection(t:WorkspaceTransport) {
        require(PRIVATE_MARKER !in t.names(t.root))
    }
    fun existing(t:WorkspaceTransport):Connection? {
        val names=t.names(t.root)
        require(PRIVATE_MARKER !in names)
        if(MARKER in names)return Connection(readMarker(t),false)
        val root=t.existingDirectory(t.root,SITE_FOLDER) ?: return null
        val scoped=scopeAt(t,root)
        val childNames=scoped.names(root)
        require(PRIVATE_MARKER !in childNames)
        return if(MARKER in childNames)Connection(readMarker(scoped),true) else null
    }
    fun connect(t:WorkspaceTransport,preferredId:String?,accepts:(String)->Boolean):Connection {
        val names=t.names(t.root)
        require(PRIVATE_MARKER !in names)
        val inSubfolder=MARKER !in names && names.isNotEmpty()
        if(inSubfolder && SITE_FOLDER !in names){
            // Before touching an ordinary folder, ensure the proposed ID fits local data.
            val id=preferredId ?: java.util.UUID.randomUUID().toString()
            require(SiteTep.validId(id) && accepts(id))
            val exchange=scopeAt(t,t.directory(t.root,SITE_FOLDER))
            check(exchange,id,true)
            return Connection(id,true)
        }
        val exchange=transport(t,inSubfolder)
        val children=exchange.names(exchange.root)
        require(PRIVATE_MARKER !in children)
        val id=if(MARKER in children) readMarker(exchange) else
            preferredId ?: java.util.UUID.randomUUID().toString()
        require(SiteTep.validId(id) && accepts(id))
        check(exchange,id,true)
        return Connection(id,inSubfolder)
    }
    private fun readMarker(t:WorkspaceTransport):String{
        val value=parse(t.read(t.root,MARKER,META_LIMIT))
        require(value.str("protocol")=="TEP" && value.str("formatVersion")=="1.0")
        Instant.parse(value.str("createdAt"))
        return value.str("workspaceId").also{require(SiteTep.validId(it))}
    }
    private const val META_LIMIT=16384
    const val PACKAGE_LIMIT=16*1024*1024
    data class Folders(val packages:String,val commits:String)
    data class Commit(val packageId:String,val bytes:Int,val sha256:String,val createdAt:String)
    private fun parse(bytes:ByteArray)=fi.vladi.tarkastussite.tep.StrictJson.objectOf(bytes)
    private fun JsonObject.str(k:String)=getValue(k).jsonPrimitive.let{require(it.isString);it.content}
    private fun JsonObject.bytes()=toString().toByteArray(Charsets.UTF_8)
    private fun marker(id:String)=buildJsonObject {
        put("protocol","TEP");put("formatVersion","1.0");put("workspaceId",id);put("createdAt",Instant.now().toString())
    }.bytes()
    fun check(t:WorkspaceTransport,id:String,initialize:Boolean=false):Folders {
        require(SiteTep.validId(id))
        val names=t.names(t.root)
        if(MARKER !in names){
            require(initialize && names.isEmpty()){"Choose an empty workspace folder"}
            t.create(t.root,MARKER,"application/json",marker(id))
        }
        require(readMarker(t)==id)
        val exchange=if(initialize)t.directory(t.root,"_TEP") else requireNotNull(t.existingDirectory(t.root,"_TEP"))
        return if(initialize)Folders(t.directory(exchange,"Packages"),t.directory(exchange,"Commits"))
        else Folders(requireNotNull(t.existingDirectory(exchange,"Packages")),requireNotNull(t.existingDirectory(exchange,"Commits")))
    }
    private fun commit(t:WorkspaceTransport,f:Folders,id:String,name:String):Commit {
        require(name.endsWith(".json"))
        val key=name.removeSuffix(".json");require(SiteTep.validId(key))
        val c=parse(t.read(f.commits,name,META_LIMIT))
        require(c.str("protocol")=="TEP" && c.str("formatVersion")=="1.0" && c.str("workspaceId")==id && c.str("packageId")==key)
        val n=c.getValue("bytes").jsonPrimitive.int
        val hash=c.str("sha256");val created=c.str("createdAt")
        require(n in 1..PACKAGE_LIMIT && hash.matches(Regex("[0-9a-f]{64}")));Instant.parse(created)
        require(c.str("path")=="_TEP/Packages/"+key+".zip")
        return Commit(key,n,hash,created)
    }
    fun publish(t:WorkspaceTransport,id:String,bytes:ByteArray):Commit {
        require(bytes.size in 1..PACKAGE_LIMIT)
        val pack=SiteTep.read(ByteArrayInputStream(bytes));SiteTep.validateProfile(pack,id)
        val key=pack.manifest.str("packageId");require(SiteTep.validId(key))
        val f=check(t,id)
        val zipName=key+".zip";val commitName=key+".json"
        require(zipName !in t.names(f.packages) && commitName !in t.names(f.commits))
        val hash=Tep.sha256(bytes)
        t.create(f.packages,zipName,"application/zip",bytes)
        val stored=t.read(f.packages,zipName,PACKAGE_LIMIT)
        require(stored.size==bytes.size && Tep.sha256(stored)==hash)
        val c=buildJsonObject {
            put("protocol","TEP");put("formatVersion","1.0");put("workspaceId",id);put("packageId",key)
            put("path","_TEP/Packages/"+zipName);put("bytes",bytes.size);put("sha256",hash);put("createdAt",Instant.now().toString())
        }.bytes()
        t.create(f.commits,commitName,"application/json",c)
        require(t.read(f.commits,commitName,META_LIMIT).contentEquals(c))
        return commit(t,f,id,commitName).also{require(it.bytes==bytes.size && it.sha256==hash)}
    }
    fun list(t:WorkspaceTransport,id:String):List<Commit> {
        val f=check(t,id);val names=t.names(f.packages).toSet()
        return t.names(f.commits).filter{it.endsWith(".json") && SiteTep.validId(it.removeSuffix(".json"))}
            .mapNotNull{runCatching{commit(t,f,id,it)}.getOrNull()}
            .filter{it.packageId+".zip" in names}.sortedByDescending{it.createdAt}
    }
    fun fetch(t:WorkspaceTransport,id:String,selected:Commit):Tep.Package {
        val f=check(t,id);require(commit(t,f,id,selected.packageId+".json")==selected)
        val bytes=t.read(f.packages,selected.packageId+".zip",PACKAGE_LIMIT)
        require(bytes.size==selected.bytes && Tep.sha256(bytes)==selected.sha256)
        val pack=SiteTep.read(ByteArrayInputStream(bytes))
        require(pack.manifest.str("packageId")==selected.packageId)
        SiteTep.validateProfile(pack,id)
        return pack
    }
}
