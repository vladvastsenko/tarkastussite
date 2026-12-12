package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate

internal data class TimeReport(
    val title:String,val period:String,val headings:List<String>,val rows:List<Row>,val totalLabel:String,
    val summaries:List<Summary> = emptyList()
) {
    data class Row(val date:String,val worker:String,val employer:String,val project:String,val start:String,val end:String,val pause:Int,val minutes:Int,val notes:String,
                   val area:String="",val work:String=""){
        fun values()=listOf(date,worker,employer,project,area,work,start,end,pause.toString(),WorkTime.formatDuration(minutes.toLong()),notes)
    }
    /** A nullable date denotes the whole selected reporting period. */
    data class Summary(val label:String,val minutes:Long,val date:String?=null)
    val totalMinutes:Long get()=rows.sumOf { it.minutes.toLong() }
    companion object {
        private data class Bucket(val date:String?,val projectId:String,val kind:Int,val reference:String?)
        private data class Subtotal(val caption:String,val minutes:Long)
        fun create(shifts:List<WorkShift>,workers:List<Worker>,projects:List<Project>,language:String,
                   from:LocalDate?,to:LocalDate?,taskTimes:List<ShiftTaskTime> = emptyList(),
                   shiftAreas:Map<String,ProjectArea> = emptyMap()):TimeReport {
            require(shifts.isNotEmpty())
            fun t(key:Int)=Labels.text(language,key)
            val people=workers.associateBy { it.id }; val sites=projects.associateBy { it.id }
            val shiftIds=shifts.mapTo(hashSetOf()){it.id}
            require(shiftIds.size==shifts.size)
            val taskRows=taskTimes.asSequence().filter{it.shiftId in shiftIds}.groupBy{it.shiftId}
            val subtotals=linkedMapOf<Bucket,Subtotal>()
            fun accumulate(key:Bucket,caption:String,minutes:Int){
                val old=subtotals[key]?.minutes ?: 0L
                subtotals[key]=Subtotal(caption,old+minutes)
            }
            val rows=shifts.sortedWith(compareBy<WorkShift>{it.date}.thenBy{it.startMinute}.thenBy{it.id}).map { s ->
                val w=people.getValue(s.workerId); val p=sites.getValue(s.projectId)
                val site=listOf(p.name,p.street,p.city).filter{it.isNotBlank()}.joinToString(" · ")
                val area=shiftAreas[s.id]?.takeIf{it.projectId==s.projectId}
                val minutes=requireNotNull(WorkTime.minutes(s))
                val portions=taskRows[s.id].orEmpty()
                if(portions.isNotEmpty())ShiftTaskAllocationRules.requireValid(s,portions)
                // Like the shift table, summaries group an overnight shift by its start date.
                // Each grouping is an alternative breakdown, not extra time in the grand total.
                for(day in listOf(s.date,null)){
                    accumulate(Bucket(day,p.id,0,null),site,minutes)
                    accumulate(Bucket(day,p.id,1,w.id),w.name,minutes)
                    if(area!=null)accumulate(Bucket(day,p.id,3,area.id),area.name,minutes)
                    if(portions.isEmpty())accumulate(Bucket(day,p.id,2,null),t(71),minutes)
                    else portions.sortedBy{it.ordinal}.forEach{
                        accumulate(Bucket(day,p.id,2,it.taskId),it.taskTitle.ifEmpty{t(71)},it.minutes)
                    }
                }
                val work=portions.sortedBy{it.ordinal}.joinToString("\n"){portion->
                    portion.taskTitle.ifEmpty{t(71)}+" · "+WorkTime.formatDuration(portion.minutes.toLong())
                }
                Row(s.date,w.name,w.employer,site,WorkTime.formatTime(s.startMinute),WorkTime.formatTime(s.endMinute)+(if(s.overnight) " (+1)" else ""),s.breakMinutes,minutes,s.notes,area?.name.orEmpty(),work)
            }
            val period=if(from==null && to==null) t(52) else "${from ?: "…"} – ${to ?: "…"}"
            val ordered=subtotals.entries.sortedWith(compareBy(
                { it.key.date==null },{ it.key.date.orEmpty() },{ sites.getValue(it.key.projectId).name },
                { it.key.projectId },{ it.key.kind },{ it.value.caption },{ it.key.reference.orEmpty() }
            ))
            val summaries=ordered.map{(key,value)->
                val heading=key.date ?: period
                val project=subtotals.getValue(Bucket(key.date,key.projectId,0,null)).caption
                val parts=when(key.kind){
                    1->listOf(t(43),value.caption)
                    2->listOf(t(63),value.caption)
                    3->listOf(ProjectAreaLabels.get(language).area,value.caption)
                    else->listOf(t(62))
                }
                Summary((listOf(heading,project)+parts).joinToString(" · "),value.minutes,key.date)
            }
            return TimeReport(t(42),period,listOf(12,43,53,1).map(::t)+ProjectAreaLabels.get(language).area+t(27)+listOf(46,47,48,50,20).map(::t),rows,t(62),summaries)
        }
    }
}
