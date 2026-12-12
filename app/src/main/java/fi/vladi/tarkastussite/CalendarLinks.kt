package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate

/** Derived deadlines, never persisted as duplicate calendar events. */
internal object CalendarLinks {
    enum class Kind(val module:Int,val label:Int){
        TASK_START(5,72),TASK_END(5,73),DELIVERY(10,202),SAFETY_DUE(9,178),
        HANDOVER(11,207),HANDOVER_DUE(11,178),WARRANTY_START(12,72),WARRANTY_END(12,73),
        WARRANTY_CLAIM(12,220),WARRANTY_INSPECTION(12,221),WARRANTY_DUE(12,178),AREA_DUE(1,178)
    }
    data class Deadline(val kind:Kind,val sourceId:String,val parentId:String,val projectId:String,
                        val date:LocalDate,val title:String){
        val key:String get()=kind.name+":"+sourceId
    }
    fun collect(tasks:List<SiteTask>,purchases:List<PurchaseItem>,deliveries:List<PurchaseDelivery>,
                rounds:List<SafetyRound>,findings:List<SafetyFinding>,handovers:List<Handover>,
                defects:List<HandoverDefect>,warranties:List<Warranty>,events:List<WarrantyEvent>,
                areas:List<ProjectArea> = emptyList(),taskAreas:Map<String,String> = emptyMap()):List<Deadline>{
        val byPurchase=deliveries.groupBy{it.purchaseId}
        val byRound=rounds.associateBy{it.id}
        val byHandover=handovers.associateBy{it.id}
        val byWarranty=warranties.associateBy{it.id}
        return buildList{
            fun addDate(kind:Kind,id:String,parent:String,project:String,raw:String?,title:String){
                val date=raw?.let{runCatching{LocalDate.parse(it)}.getOrNull()} ?: return
                if(date.year in 1900..2100)add(Deadline(kind,id,parent,project,date,title))
            }
            val tasksByArea=tasks.mapNotNull{task->taskAreas[task.id]?.let{it to task}}.groupBy({it.first},{it.second})
            for(area in areas){
                val own=tasksByArea[area.id].orEmpty().filter{it.projectId==area.projectId}
                if(own.isEmpty() || own.any{it.status!="done"})addDate(Kind.AREA_DUE,area.id,area.id,area.projectId,area.dueDate,area.name)
            }
            for(t in tasks.filter{it.status!="done"}){
                if(t.actualStart==null && t.status=="planned")addDate(Kind.TASK_START,t.id,t.id,t.projectId,t.startDate,t.title)
                addDate(Kind.TASK_END,t.id,t.id,t.projectId,t.endDate,t.title)
            }
            for(p in purchases.filter{it.status=="ordered"}){
                if(runCatching{PurchaseRules.remaining(p,byPurchase[p.id].orEmpty()).signum()>0}.getOrDefault(false))
                    addDate(Kind.DELIVERY,p.id,p.id,p.projectId,p.expectedDate,p.description)
            }
            for(f in findings.filter{it.closedDate==null}){
                val r=byRound[f.roundId] ?: continue
                addDate(Kind.SAFETY_DUE,f.id,r.id,r.projectId,f.dueDate,f.description)
            }
            for(h in handovers.filter{it.decision=="draft"})
                addDate(Kind.HANDOVER,h.id,h.id,h.projectId,h.date,h.title)
            for(d in defects.filter{it.closedDate==null}){
                val h=byHandover[d.handoverId] ?: continue
                addDate(Kind.HANDOVER_DUE,d.id,h.id,h.projectId,d.dueDate,d.description)
            }
            for(w in warranties){
                addDate(Kind.WARRANTY_START,w.id,w.id,w.projectId,w.startDate,w.title)
                addDate(Kind.WARRANTY_END,w.id,w.id,w.projectId,w.endDate,w.title)
            }
            for(e in events.filter{it.closedDate==null}){
                val w=byWarranty[e.warrantyId] ?: continue
                val kind=when(e.kind){"claim"->Kind.WARRANTY_CLAIM;"inspection"->Kind.WARRANTY_INSPECTION;else->null}
                if(kind!=null)addDate(kind,e.id,w.id,w.projectId,e.date,e.description)
                addDate(Kind.WARRANTY_DUE,e.id,w.id,w.projectId,e.dueDate,e.description)
            }
        }.distinctBy{it.key}.sortedWith(compareBy<Deadline>{it.date}.thenBy{it.kind.ordinal}.thenBy{it.key})
    }
}
