package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate

internal data class TimeReport(val title:String,val period:String,val headings:List<String>,val rows:List<Row>,val totalLabel:String) {
    data class Row(val date:String,val worker:String,val employer:String,val project:String,val start:String,val end:String,val pause:Int,val minutes:Int,val notes:String)
    val totalMinutes:Long get()=rows.sumOf { it.minutes.toLong() }
    companion object {
        fun create(shifts:List<WorkShift>,workers:List<Worker>,projects:List<Project>,language:String,from:LocalDate?,to:LocalDate?):TimeReport {
            require(shifts.isNotEmpty())
            fun t(key:Int)=Labels.text(language,key)
            val people=workers.associateBy { it.id }; val sites=projects.associateBy { it.id }
            val rows=shifts.sortedWith(compareBy<WorkShift>{it.date}.thenBy{it.startMinute}.thenBy{it.id}).map { s ->
                val w=people.getValue(s.workerId); val p=sites.getValue(s.projectId)
                Row(s.date,w.name,w.employer,listOf(p.name,p.street,p.city).filter{it.isNotBlank()}.joinToString(" · "),WorkTime.formatTime(s.startMinute),WorkTime.formatTime(s.endMinute)+(if(s.overnight) " (+1)" else ""),s.breakMinutes,requireNotNull(WorkTime.minutes(s)),s.notes)
            }
            val period=if(from==null && to==null) t(52) else "${from ?: "…"} – ${to ?: "…"}"
            return TimeReport(t(42),period,listOf(12,43,53,1,46,47,48,50,20).map(::t),rows,t(62))
        }
    }
}
