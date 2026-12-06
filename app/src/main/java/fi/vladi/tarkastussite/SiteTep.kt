package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import fi.vladi.tarkastussite.tep.Tep
import kotlinx.serialization.json.*
import java.util.UUID

/** Revision-aware common client/project profile. Explicit import, no automatic merges or deletion. */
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
    // Common records only: avoid materializing large unknown attachments on phones.
    private const val RAW_BUDGET=8L*1024*1024
    private val limits=Tep.Limits(totalBytes=RAW_BUDGET,entryBytes=65536,manifestBytes=256*1024,entries=501,
        compressedBytes=16L*1024*1024,recordsOnly=true)
    fun read(input:java.io.InputStream)=Tep.read(input,limits)
    fun validateProfile(pack:Tep.Package,workspace:String) {
        require(validId(workspace) && pack.manifest.str("workspaceId")==workspace)
        require(pack.records.isNotEmpty() && pack.records.size<=500 && pack.records.size==pack.manifest.getValue("entries").jsonArray.size)
        require(pack.recordBytes.size==pack.records.size && pack.recordBytes.values.sumOf{it.size.toLong()}<=RAW_BUDGET)
        require(pack.records.map{it.str("revisionId")}.toSet()==pack.recordBytes.keys)
        require(pack.recordBytes.values.all{it.size in 1..65536})
        for(r in pack.records) {
            require(r.str("schemaVersion")=="1.0" && r.str("entityType") in listOf("client","project") && r.str("status")=="active")
            require(r.getValue("revision").jsonPrimitive.long in 1L..500L && r.getValue("parents").jsonArray.size<=1)
            require(validId(r.str("entityId")) && validId(r.str("revisionId")))
            val raw=pack.recordBytes.getValue(r.str("revisionId"))
            require(fi.vladi.tarkastussite.tep.StrictJson.objectOf(raw)==r)
            if(r.str("entityType")=="client") require(r["projectId"]==null || r["projectId"]==JsonNull)
            else require(r.str("projectId")==r.str("entityId"))
            if(r.str("entityType")=="client")decodeClient(r) else decodeProject(r)
        }
        pack.records.groupBy{it.str("entityId")}.values.forEach{rows->TepHistory.chain(rows.map{TepHistory.parse(pack.recordBytes.getValue(it.str("revisionId")),workspace)})}
    }
    fun decodeClient(r:JsonObject):Client {
        require(r.str("entityType")=="client")
        val b=r.getValue("payload").jsonObject
        return Client(id=r.str("entityId"),name=bounded(b.str("name")).also{require(it.isNotBlank())},contact=bounded(b.optional("contact")),
            createdAt=r.str("createdAt"),modifiedAt=r.str("modifiedAt"))
    }
    /** Names for the already validated receive preview; no extra information is written to Drive. */
    fun projectNames(pack:Tep.Package):List<String> = pack.records.filter{it.str("entityType")=="project"}
        .groupBy{it.str("entityId")}.values.map{revisions->
            decodeProject(revisions.maxBy{it.getValue("revision").jsonPrimitive.long}).name
        }
    fun decodeProject(r:JsonObject):Project {
        require(r.str("entityType")=="project")
        val b=r.getValue("payload").jsonObject;val a=b.getValue("address").jsonObject
        val client=b.str("clientId");require(validId(client))
        return Project(id=r.str("entityId"),clientId=client,name=bounded(b.str("name")).also{require(it.isNotBlank())},street=bounded(a.optional("street")),city=bounded(a.optional("city")),
            country=bounded(a.str("country"),2).also{require(it.matches(Regex("[A-Z]{2}")))},createdAt=r.str("createdAt"),modifiedAt=r.str("modifiedAt"))
    }
    private fun history(dao:SiteDao,head:TepRoot):List<TepHistory.Revision> {
        val rows=dao.tepRevisions(head.entityId)
        require(rows.all{it.workspaceId==head.workspaceId && it.sha256==Tep.sha256(it.raw)})
        val chain=TepHistory.chain(rows.map{TepHistory.parse(it.raw,head.workspaceId)})
        require(chain.last().id==head.revisionId && chain.last().hash==head.sha256 && head.sha256==Tep.sha256(head.raw))
        return chain
    }
    private fun head(r:JsonObject,raw:ByteArray,workspace:String,projectionHash:String)=TepRoot(
        r.str("entityId"),r.str("entityType"),workspace,r.str("revisionId"),Tep.sha256(raw),raw,projectionHash)
    private fun store(dao:SiteDao,workspace:String,v:TepHistory.Revision) {
        val old=dao.tepRevision(v.id)
        if(old!=null)require(old.entityId==v.entity && old.workspaceId==workspace && old.sha256==v.hash && old.raw.contentEquals(v.raw))
        else dao.insertTepRevision(TepRevision(v.id,v.entity,workspace,v.hash,v.raw))
    }
    private fun objectOf(raw:ByteArray)=Json.parseToJsonElement(raw.toString(Charsets.UTF_8)).jsonObject
    fun importRoots(dao:SiteDao,workspace:String,pack:Tep.Package):Int {
        validateProfile(pack,workspace)
        val heads=dao.tepRoots().associateBy{it.entityId}
        require(heads.values.all{it.workspaceId==workspace})
        val clients=dao.clients().associateBy{it.id}.toMutableMap()
        val projects=dao.projects().associateBy{it.id}.toMutableMap()
        var changed=0
        val groups=pack.records.groupBy{it.str("entityId")}.values.sortedBy{if(it.first().str("entityType")=="client")0 else 1}
        for(rows in groups) {
            val incoming=TepHistory.chain(rows.map{TepHistory.parse(pack.recordBytes.getValue(it.str("revisionId")),workspace)})
            val latest=incoming.last();val id=latest.entity;val type=latest.type;val old=heads[id]
            require(old==null || old.entityType==type)
            val extension=TepHistory.extension(if(old==null)emptyList() else history(dao,old),incoming)
            if(old==null)require(id !in clients && id !in projects)
            else if(type=="client")require(id in clients && id !in projects) else require(id in projects && id !in clients)
            if(extension.isEmpty())continue
            val r=objectOf(latest.raw)
            val ph=if(type=="client") {
                val v=decodeClient(r)
                if(old!=null){val c=clients.getValue(id);require(old.projectionHash==projection(clientPayload(c),c.createdAt,c.modifiedAt)){"Unpublished local edit"};check(dao.updateClient(v)==1)}
                else dao.insertClient(v)
                clients[id]=v;projection(clientPayload(v),v.createdAt,v.modifiedAt)
            } else {
                val v=decodeProject(r);require(v.clientId in clients)
                if(old!=null){val p=projects.getValue(id);require(old.projectionHash==projection(projectPayload(p),p.createdAt,p.modifiedAt)){"Unpublished local edit"};check(dao.updateProject(v)==1)}
                else dao.insertProject(v)
                projects[id]=v;projection(projectPayload(v),v.createdAt,v.modifiedAt)
            }
            extension.forEach{store(dao,workspace,it)}
            val h=head(r,latest.raw,workspace,ph)
            if(old==null)dao.insertTepRoot(h) else check(dao.updateTepRoot(h)==1)
            changed++
        }
        return changed
    }
    fun exportRoots(dao:SiteDao,workspace:String,device:String,projectId:String):List<ByteArray> {
        require(validId(workspace) && validId(device) && validId(projectId))
        val heads=dao.tepRoots().associateBy{it.entityId};require(heads.values.all{it.workspaceId==workspace})
        val p=requireNotNull(dao.projects().find{it.id==projectId});val c=requireNotNull(dao.clients().find{it.id==p.clientId})
        fun revisions(type:String,id:String,created:String,modified:String,payload:JsonObject):List<ByteArray> {
            require(validId(id))
            val ph=projection(payload,created,modified)
            val old=heads[id]
            val previous=if(old==null)emptyList() else history(dao,old)
            require(old==null || old.entityType==type)
            if(old!=null && old.projectionHash==ph)return previous.map{it.raw}
            val r=if(old==null)envelope(type,id,workspace,device,created,modified,payload) else {
                require(previous.size<500)
                val prior=objectOf(old.raw)
                // Preserve unknown envelope and payload keys, including nested address keys.
                val oldPayload=prior.getValue("payload").jsonObject
                val merged=buildJsonObject {
                    oldPayload.forEach{(k,v)->put(k,v)}
                    payload.forEach{(k,v)->
                        if(k=="address" && oldPayload[k] is JsonObject && v is JsonObject)put(k,JsonObject(oldPayload.getValue(k).jsonObject+v))
                        else put(k,v)
                    }
                }
                buildJsonObject {
                    prior.forEach{(k,v)->put(k,v)}
                    put("sourceApp","site");put("sourceAppVersion","0.1.0");put("authorDeviceId",device)
                    put("modifiedAt",modified);put("revision",previous.size+1)
                    put("revisionId",UUID.randomUUID().toString());put("parents",buildJsonArray{add(old.revisionId)})
                    put("payload",merged)
                }
            }
            Tep.record(r,workspace)
            if(type=="client")decodeClient(r) else decodeProject(r)
            val raw=r.toString().toByteArray(Charsets.UTF_8)
            val revision=TepHistory.parse(raw,workspace)
            TepHistory.chain(previous+revision)
            store(dao,workspace,revision)
            val h=head(r,raw,workspace,ph)
            if(old==null)dao.insertTepRoot(h) else check(dao.updateTepRoot(h)==1)
            return previous.map{it.raw}+listOf(raw)
        }
        val records=revisions("client",c.id,c.createdAt,c.modifiedAt,clientPayload(c))+revisions("project",p.id,p.createdAt,p.modifiedAt,projectPayload(p))
        require(records.size<=500 && records.sumOf{it.size.toLong()}<=RAW_BUDGET-256*1024)
        return records
    }
}
