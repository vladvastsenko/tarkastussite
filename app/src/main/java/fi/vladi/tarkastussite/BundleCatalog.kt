package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*

internal object BundleCatalog {
    data class Item(val key:String,val kind:String,val id:String,val title:String)
    fun create(s:SiteSnapshot,p:Project,internal:Boolean,lang:String):List<Item> {
        fun t(k:Int)=Labels.text(lang,k)
        return buildList {
            fun item(kind:String,id:String,key:Int,title:String="") {add(Item(kind+":"+id,kind,id,t(key)+(if(title.isBlank())"" else " · "+title)))}
            // Conservative customer allowlist. Other modules are internal only.
            s.handovers.filter{it.projectId==p.id && (internal || it.decision!="draft")}.forEach{item("handover",it.id,207,it.title+" · "+it.date)}
            s.warranties.filter{it.projectId==p.id}.forEach{item("warranty",it.id,217,it.title)}
            val estimates=s.estimates.filter{it.projectId==p.id}
            val ids=estimates.map{it.id}.toSet()
            estimates.filter{e->s.estimateLines.any{it.estimateId==e.id}}.forEach{
                item("offer",it.id,103,it.title)
                if(internal)item("estimate",it.id,104,it.title)
            }
            s.changes.filter{it.estimateId in ids && (internal || it.status=="approved")}.forEach{item("change",it.id,110,it.title)}
            if(internal) {
                if(s.diary.any{it.projectId==p.id})item("diary",p.id,2)
                if(s.shifts.any{it.projectId==p.id})item("time",p.id,42)
                if(s.tasks.any{it.projectId==p.id})item("tasks",p.id,63)
                s.safetyRounds.filter{it.projectId==p.id}.forEach{item("safety",it.id,153,it.method+" · "+it.date)}
                s.purchases.filter{it.projectId==p.id}.forEach{item("purchase",it.id,190,it.description)}
                s.financialEntries.filter{it.projectId==p.id}.map{it.currency}.distinct().sorted().forEach{item("finance",it,128,it)}
            }
        }
    }
}
