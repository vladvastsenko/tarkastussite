package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.SiteTask
import java.time.LocalDate

internal object TaskRules {
    val statuses=listOf("planned","in_progress","blocked","done")
    private fun date(value:String):LocalDate? =
        if(value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) runCatching { LocalDate.parse(value) }.getOrNull() else null
    fun valid(value:SiteTask):Boolean {
        val start=date(value.startDate) ?: return false
        val end=date(value.endDate) ?: return false
        return value.title.isNotBlank() && value.projectId.isNotBlank() && value.status in statuses && !end.isBefore(start)
    }
    fun overdue(value:SiteTask,today:LocalDate):Boolean =
        value.status!="done" && date(value.endDate)?.isBefore(today)==true
    fun selected(values:List<SiteTask>,projectId:String?,status:String?):List<SiteTask> =
        values.filter { (projectId==null || it.projectId==projectId) && (status==null || it.status==status) }
}
