package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*

/** A reviewed, per-export projection. No changes to diary or source records. */
internal object DiaryLinkReport {
    enum class Group(val label:Int){TIME(42),TASKS(63),DELIVERIES(27),SAFETY(153),CHECKLISTS(375),STOCK(381)}
    data class Section(val group:Group,val label:Int,val rows:List<String>)
    fun sections(day:DiaryLinks.Day,workers:List<Worker>,suppliers:List<Supplier>,language:String,
                 selected:Set<Group>,includeWorkerNames:Boolean=false):List<Section>{
        fun t(key:Int)=Labels.text(language,key)
        val workerNames=workers.associate{it.id to it.name}
        val supplierNames=suppliers.associate{it.id to it.name}
        return buildList{
            fun addRows(group:Group,label:Int,rows:List<String>){
                if(group in selected && rows.isNotEmpty())add(Section(group,label,rows))
            }
            if(Group.TIME in selected && day.shifts.isNotEmpty()){
                val summary=listOf(t(25)+": "+day.workerCount,t(50)+": "+WorkTime.formatDuration(day.minutes))
                val details=if(includeWorkerNames)day.shifts.map{shift->
                    listOf(workerNames[shift.workerId].orEmpty(),
                        WorkTime.formatTime(shift.startMinute)+"–"+WorkTime.formatTime(shift.endMinute),
                        if(shift.overnight)t(49) else "",WorkTime.formatDuration(requireNotNull(WorkTime.minutes(shift)).toLong()))
                        .filter(String::isNotBlank).joinToString(" · ")
                }else emptyList()
                addRows(Group.TIME,42,summary+details)
            }
            addRows(Group.TASKS,80,day.started.map{it.title})
            addRows(Group.TASKS,81,day.finished.map{it.title})
            addRows(Group.DELIVERIES,27,day.deliveries.map{(item,delivery)->
                listOf(item.description,supplierNames[item.supplierId].orEmpty(),
                    t(197)+": "+delivery.accepted+" "+item.unit,t(198)+": "+delivery.rejected+" "+item.unit,
                    delivery.reference).filter(String::isNotBlank).joinToString(" · ")
            })
            addRows(Group.SAFETY,153,day.rounds.map{listOf(it.method,it.scope,it.notes).filter(String::isNotBlank).joinToString(" · ")})
            addRows(Group.SAFETY,173,day.findings.map{listOf(it.zone,it.description,it.action).filter(String::isNotBlank).joinToString(" · ")})
            addRows(Group.SAFETY,180,day.corrections.map{listOf(it.zone,it.description,it.closureNote).filter(String::isNotBlank).joinToString(" · ")})
            addRows(Group.CHECKLISTS,375,day.checklists.map{it.title+" · "+t(69)+": "+it.checks.count{c->c=='1'}+"/"+it.checks.length})
            // Actual accepted deliveries are already in DELIVERIES. Only manual movements here.
            addRows(Group.STOCK,385,day.stock.filter{it.direction=="in"}.map{it.material+" · "+it.quantity+" "+it.unit})
            addRows(Group.STOCK,383,day.stock.filter{it.direction=="out"}.map{it.material+" · "+it.quantity+" "+it.unit})
        }
    }
}
