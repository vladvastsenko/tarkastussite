package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.WorkspaceDocument
import fi.vladi.tarkastussite.tep.Tep
import kotlinx.serialization.json.*
import java.time.Instant
import java.util.UUID

/** Separate immutable PDF delivery profile. Does not claim editable report interchange. */
internal object WorkspaceDocuments {
    const val LIMIT=16*1024*1024
    private val sources=listOf("site","cloud","pro")
    data class Ref(val value:WorkspaceDocument,val folder:String)
    private fun JsonObject.str(k:String)=getValue(k).jsonPrimitive.let{require(it.isString);it.content}
    fun checkPdf(bytes:ByteArray) {
        require(bytes.size in 8..LIMIT && bytes.copyOfRange(0,5).contentEquals("%PDF-".toByteArray(Charsets.US_ASCII)))
    }
    private fun folder(t:WorkspaceTransport,workspace:String,project:String,kind:String,source:String,create:Boolean=false):String? {
        WorkspaceProtocol.check(t,workspace);require(SiteTep.validId(project) && source in sources)
        fun child(parent:String,name:String)=if(create)t.directory(parent,name)else t.existingDirectory(parent,name)
        val projects=child(t.root,"Projects") ?: return null
        val p=child(projects,project) ?: return null
        return when(kind) {
            "plan"->child(p,"Plans")
            "report"->child(p,"Reports")?.let{child(it,source.replaceFirstChar{c->c.uppercaseChar()})}
            else->error("Unsupported document kind")
        }
    }
    private fun decode(raw:ByteArray,workspace:String,project:String,kind:String,source:String?,id:String):WorkspaceDocument {
        require(raw.size in 1..16384 && SiteTep.validId(id))
        val r=fi.vladi.tarkastussite.tep.StrictJson.objectOf(raw)
        require(r.str("protocol")=="TEP-PDF" && r.str("formatVersion")=="1.0")
        require(r.str("workspaceId")==workspace && r.str("projectId")==project && r.str("documentId")==id && r.str("kind")==kind)
        val app=r.str("sourceApp");require(app in sources && (source==null || app==source))
        require(r.str("mimeType")=="application/pdf" && r.str("path")==id+".pdf")
        val n=r.getValue("bytes").jsonPrimitive.int;val hash=r.str("sha256");val created=r.str("createdAt");val title=r.str("title")
        require(n in 8..LIMIT && hash.matches(Regex("[0-9a-f]{64}")) && title.isNotBlank() && title.length<=200 && title.none{it.code<32})
        Instant.parse(created)
        return WorkspaceDocument(id,workspace,project,kind,app,title,n,hash,created,Tep.sha256(raw))
    }
    fun publish(t:WorkspaceTransport,workspace:String,project:String,kind:String,title:String,bytes:ByteArray):WorkspaceDocument {
        checkPdf(bytes);require(title.isNotBlank() && title.length<=200 && title.none{it.code<32})
        val f=requireNotNull(folder(t,workspace,project,kind,"site",create=true))
        val id=UUID.randomUUID().toString()
        val raw=buildJsonObject {
            put("protocol","TEP-PDF");put("formatVersion","1.0");put("workspaceId",workspace);put("projectId",project)
            put("documentId",id);put("kind",kind);put("sourceApp","site");put("title",title);put("mimeType","application/pdf")
            put("path",id+".pdf");put("bytes",bytes.size);put("sha256",Tep.sha256(bytes));put("createdAt",Instant.now().toString())
        }.toString().toByteArray(Charsets.UTF_8)
        val doc=decode(raw,workspace,project,kind,if(kind=="plan")null else "site",id)
        require(id+".json" !in t.names(f))
        t.create(f,id+".pdf","application/pdf",bytes)
        val stored=t.read(f,id+".pdf",LIMIT);require(stored.size==doc.bytes && Tep.sha256(stored)==doc.sha256)
        t.create(f,id+".json","application/json",raw)
        require(t.read(f,id+".json",16384).contentEquals(raw))
        return doc
    }
    fun list(t:WorkspaceTransport,workspace:String,project:String):List<Ref> {
        val folders=listOf(Triple("plan",null,folder(t,workspace,project,"plan","site")))+
            sources.map{Triple("report",it,folder(t,workspace,project,"report",it))}
        val result=mutableListOf<Ref>()
        for((kind,source,f) in folders) {
            if(f==null)continue
            val names=t.names(f).toSet()
            for(name in names.filter{it.endsWith(".json") && SiteTep.validId(it.removeSuffix(".json"))}) {
                val id=name.removeSuffix(".json");if(id+".pdf" !in names)continue
                val doc=runCatching{decode(t.read(f,name,16384),workspace,project,kind,source,id)}.getOrNull() ?: continue
                result.add(Ref(doc,f))
            }
        }
        require(result.map{it.value.id}.distinct().size==result.size)
        return result.sortedByDescending{it.value.createdAt}
    }
    fun fetch(t:WorkspaceTransport,ref:Ref):ByteArray {
        val v=ref.value
        val f=requireNotNull(folder(t,v.workspaceId,v.projectId,v.kind,v.sourceApp));require(f==ref.folder)
        val current=decode(t.read(f,v.id+".json",16384),v.workspaceId,v.projectId,v.kind,if(v.kind=="plan")null else v.sourceApp,v.id)
        require(current.descriptorHash==v.descriptorHash)
        val bytes=t.read(f,v.id+".pdf",LIMIT);checkPdf(bytes)
        require(bytes.size==v.bytes && Tep.sha256(bytes)==v.sha256)
        return bytes
    }
}
