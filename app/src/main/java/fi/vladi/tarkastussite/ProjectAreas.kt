package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate

/** One area per task or recorded shift; no redistribution of pre-existing project records. */
internal object ProjectAreas {
    fun valid(area:ProjectArea):Boolean =
        area.id.isNotBlank() && area.id.length<=200 && area.projectId.isNotBlank() &&
            area.name==area.name.trim() && area.name.length in 1..120 &&
            (area.dueDate==null || date(area.dueDate)!=null)

    fun date(raw:String):LocalDate?=runCatching { LocalDate.parse(raw) }.getOrNull()?.takeIf{it.year in 1900..2100 && it.toString()==raw}

    data class Stats(val total:Int,val done:Int,val overdue:Int,val minutes:Long) {
        val remaining:Int get()=total-done
        val complete:Boolean get()=total>0 && done==total
    }

    fun stats(area:ProjectArea,tasks:List<SiteTask>,shifts:List<WorkShift>,
              taskAreas:Map<String,String>,shiftAreas:Map<String,String>,today:LocalDate):Stats {
        val work=tasks.filter{it.projectId==area.projectId && taskAreas[it.id]==area.id}.distinctBy{it.id}
        val minutes=shifts.asSequence().filter{it.projectId==area.projectId && shiftAreas[it.id]==area.id}
            .distinctBy{it.id}.sumOf{WorkTime.minutes(it)?.toLong() ?: 0L}
        return Stats(work.size,work.count{it.status=="done"},work.count{TaskRules.overdue(it,today)},minutes)
    }
}
