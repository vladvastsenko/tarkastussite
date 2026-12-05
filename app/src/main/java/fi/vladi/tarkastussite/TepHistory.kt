package fi.vladi.tarkastussite

import kotlinx.serialization.json.*
import fi.vladi.tarkastussite.tep.Tep

/** First revision-aware profile: complete single-parent chains, no automatic branch selection. */
internal object TepHistory {
    data class Revision(val id:String,val entity:String,val type:String,val number:Long,val parents:List<String>,val created:String,val raw:ByteArray) {
        val hash:String get()=Tep.sha256(raw)
    }
    fun parse(raw:ByteArray,workspace:String):Revision {
        require(raw.size in 1..65536)
        val r=Tep.record(Json.parseToJsonElement(raw.toString(Charsets.UTF_8)).jsonObject,workspace)
        fun str(k:String)=r.getValue(k).jsonPrimitive.content
        return Revision(str("revisionId"),str("entityId"),str("entityType"),r.getValue("revision").jsonPrimitive.long,r.getValue("parents").jsonArray.map{it.jsonPrimitive.content},str("createdAt"),raw)
    }
    fun chain(revisions:List<Revision>):List<Revision> {
        require(revisions.isNotEmpty() && revisions.size<=500)
        val sorted=revisions.sortedBy{it.number}
        val root=sorted.first()
        require(sorted.map{it.id}.distinct().size==sorted.size)
        sorted.forEachIndexed{i,v->
            require(v.entity==root.entity && v.type==root.type && v.created==root.created)
            require(v.number==i.toLong()+1)
            require(v.parents==if(i==0)emptyList() else listOf(sorted[i-1].id))
        }
        return sorted
    }
    /** Incoming complete chain may be equal, older, or an extension; divergent bytes/IDs are conflicts. */
    fun extension(local:List<Revision>,incoming:List<Revision>):List<Revision> {
        val a=if(local.isEmpty())emptyList() else chain(local)
        val b=chain(incoming)
        for(i in 0 until minOf(a.size,b.size)) {
            require(a[i].id==b[i].id && a[i].hash==b[i].hash){"Divergent TEP revision"}
        }
        return b.drop(a.size)
    }
}
