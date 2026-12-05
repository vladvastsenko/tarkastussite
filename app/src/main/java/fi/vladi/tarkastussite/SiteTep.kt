package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import fi.vladi.tarkastussite.tep.Tep
import kotlinx.serialization.json.*
import java.util.UUID

/** Initial, add-only TEP profile. No automatic updates, merges or deletion. */
internal object SiteTep {
    private fun JsonObject.str(k:String)=getValue(k).jsonPrimitive.let{require(it.isString);it.content}
    private fun JsonObject.optional(k:String)=if(this[k]==null || this[k]==JsonNull) "" else str(k)
    fun validId(s:String)=runCatching{UUID.fromString(s).toString()==s}.getOrDefault(false)
    private fun bounded(s:String,max:Int=4096):String {require(s.length<=max);return s}
    private fun clientPayload(c:Client)=buildJsonObject{put("name",c.name);put("contact",c.contact)}
    private fun projectPayload(p:Project)=buildJsonObject{
        put("name",p.name);put("clientId",p.clientId)
        put("address",buildJsonObject{put("street",p.street);put("city",p.city);put("country",p.country)})
    }
    private fun projection(payload:JsonObject,created:String,modified:String)=Tep.sha256(buildJsonObject{
        put("payload",payload);put("createdAt",created);put("modifiedAt",modified)
    }.toString().toByteArray(Charsets.UTF_8))
    private fun envelope(type:String,id:String,workspace:String,device:String,created:String,modified:String,payload:JsonObject)=buildJsonObject{
        put("schemaVersion","1.0");put("entityType",type);put("entityId",id);put("workspaceId",workspace)
        put("projectId",if(type=="project")JsonPrimitive(id) else JsonNull)
        put("sourceApp","site");put("sourceAppVersion","0.1.0");put("authorDeviceId",device)
        put("createdAt",created);put("modifiedAt",modified);put("revision",1)
        put("revisionId",UUID.randomUUID().toString());put("parents",buildJsonArray{});put("status","active");put("payload",payload)
    }
    fun validateProfile(pack:Tep.Package,workspace:String) {
        require(validId(workspace) && pack.manifest.str("workspaceId")==workspace)
        require(pack.records.isNotEmpty() && pack.records.size<=500 && pack.records.size==pack.manifest.getValue("entries").jsonArray.size)
        require(pack.records.map{it.str("entityId")}.distinct().size==pack.records.size)
        for(r in pack.records) {
            require(r.str("schemaVersion")=="1.0" && r.str("entityType") in listOf("client","project") && r.str("status")=="active")
            require(r.getValue("revision").jsonPrimitive.long==1L && r.getValue("parents").jsonArray.isEmpty())
            require(validId(r.str("entityId")) && validId(r.str("revisionId")))
            require(pack.recordBytes.getValue(r.str("revisionId")).size<=65536)
            if(r.str("entityType")=="client") require(r["projectId"]==null || r["projectId"]==JsonNull)
            else require(r.str("projectId")==r.str("entityId"))
        }
    }
    fun decodeClient(r:JsonObject):Client {
        require(r.str("entityType")=="client")
        val b=r.getValue("payload").jsonObject
        return Client(id=r.str("entityId"),name=bounded(b.str("name")).also{require(it.isNotBlank())},contact=bounded(b.optional("contact")),
            createdAt=r.str("createdAt"),modifiedAt=r.str("modifiedAt"))
    }
    fun decodeProject(r:JsonObject):Project {
        require(r.str("entityType")=="project")
        val b=r.getValue("payload").jsonObject;val a=b.getValue("address").jsonObject
        val client=b.str("clientId");require(validId(client))
        return Project(id=r.str("entityId"),clientId=client,name=bounded(b.str("name")).also{require(it.isNotBlank())},street=bounded(a.optional("street")),city=bounded(a.optional("city")),
            country=bounded(a.str("country"),2).also{require(it.matches(Regex("[A-Z]{2}")))},createdAt=r.str("createdAt"),modifiedAt=r.str("modifiedAt"))
    }
    fun importRoots(dao:SiteDao,workspace:String,pack:Tep.Package):Int {
        validateProfile(pack,workspace)
        val roots=dao.tepRoots().associateBy{it.entityId}
        require(roots.values.all{it.workspaceId==workspace})
        val knownClients=dao.clients().map{it.id}.toMutableSet();val knownProjects=dao.projects().map{it.id}.toMutableSet()
        var inserted=0
        for(r in pack.records.sortedBy{if(it.str("entityType")=="client")0 else 1}) {
            val id=r.str("entityId");val type=r.str("entityType");val rev=r.str("revisionId")
            val raw=pack.recordBytes.getValue(rev);val hash=Tep.sha256(raw)
            val old=roots[id]
            if(old!=null) {
                require(old.revisionId==rev && old.sha256==hash && old.entityType==type)
                require(if(type=="client")id in knownClients else id in knownProjects)
                continue
            }
            require(id !in knownClients && id !in knownProjects && roots.values.none{it.revisionId==rev})
            val projectionHash=if(type=="client") {
                val c=decodeClient(r);dao.insertClient(c);knownClients.add(c.id);projection(clientPayload(c),c.createdAt,c.modifiedAt)
            } else {
                val p=decodeProject(r);require(p.clientId in knownClients);dao.insertProject(p);knownProjects.add(p.id);projection(projectPayload(p),p.createdAt,p.modifiedAt)
            }
            dao.insertTepRoot(TepRoot(id,type,workspace,rev,hash,raw,projectionHash));inserted++
        }
        return inserted
    }
    fun exportRoots(dao:SiteDao,workspace:String,device:String,projectId:String):List<ByteArray> {
        require(validId(workspace) && validId(device) && validId(projectId))
        val roots=dao.tepRoots().associateBy{it.entityId};require(roots.values.all{it.workspaceId==workspace})
        val p=requireNotNull(dao.projects().find{it.id==projectId});val c=requireNotNull(dao.clients().find{it.id==p.clientId})
        fun root(type:String,id:String,created:String,modified:String,payload:JsonObject):ByteArray {
            require(validId(id))
            val ph=projection(payload,created,modified)
            val old=roots[id]
            if(old!=null) {
                require(old.entityType==type && old.projectionHash==ph && old.sha256==Tep.sha256(old.raw))
                return old.raw
            }
            val r=Tep.record(envelope(type,id,workspace,device,created,modified,payload),workspace)
            if(type=="client")decodeClient(r) else decodeProject(r)
            val raw=r.toString().toByteArray(Charsets.UTF_8);require(raw.size<=65536)
            dao.insertTepRoot(TepRoot(id,type,workspace,r.str("revisionId"),Tep.sha256(raw),raw,ph))
            return raw
        }
        return listOf(root("client",c.id,c.createdAt,c.modifiedAt,clientPayload(c)),root("project",p.id,p.createdAt,p.modifiedAt,projectPayload(p)))
    }
}
