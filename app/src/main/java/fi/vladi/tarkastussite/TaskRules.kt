package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.SiteTask
import fi.vladi.tarkastussite.data.TaskDependency
import java.time.LocalDate

internal object TaskRules {
    val statuses=listOf("planned","in_progress","blocked","done")
    private fun date(value:String):LocalDate? =
        if(value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) runCatching { LocalDate.parse(value) }.getOrNull() else null
    fun valid(value:SiteTask):Boolean {
        val start=date(value.startDate) ?: return false
        val end=date(value.endDate) ?: return false
        val actualStart=value.actualStart?.let { date(it) ?: return false }
        val actualEnd=value.actualEnd?.let { date(it) ?: return false }
        if(actualEnd!=null && (actualStart==null || actualEnd.isBefore(actualStart))) return false
        return value.title.isNotBlank() && value.projectId.isNotBlank() && value.status in statuses && !end.isBefore(start) &&
            value.progress in 0..100 && (value.status=="done")== (value.progress==100)
    }
    fun validDependencies(value:SiteTask, predecessors:List<String>, current:List<SiteTask>, edges:List<TaskDependency>):Boolean {
        if(predecessors.distinct().size!=predecessors.size || value.id in predecessors) return false
        val byId=(current.filter { it.id!=value.id }+value).associateBy { it.id }
        if(predecessors.any { byId[it]?.projectId!=value.projectId }) return false
        // Replacing a task's project must not leave cross-project incoming edges either.
        val next=edges.filter { it.taskId!=value.id }+predecessors.map { TaskDependency(value.id,it) }
        if(next.any { byId[it.taskId]?.projectId==null || byId[it.taskId]?.projectId!=byId[it.predecessorId]?.projectId }) return false
        val outgoing=next.groupBy { it.taskId }
        // Iterative reachability avoids a recursive stack limit on large schedules.
        val queue=java.util.ArrayDeque<String>()
        predecessors.forEach { queue.add(it) }
        val seen=mutableSetOf<String>()
        while(queue.isNotEmpty()) {
            val id=queue.removeFirst()
            if(id==value.id) return false
            if(seen.add(id)) outgoing[id].orEmpty().forEach { queue.add(it.predecessorId) }
        }
        return true
    }
    fun scheduleConflict(value:SiteTask, current:List<SiteTask>, edges:List<TaskDependency>):Boolean {
        val byId=current.associateBy { it.id }
        return edges.filter { it.taskId==value.id }.any { edge ->
            byId[edge.predecessorId]?.let { !LocalDate.parse(it.endDate).isBefore(LocalDate.parse(value.startDate)) } ?: true
        }
    }
    fun overdue(value:SiteTask,today:LocalDate):Boolean =
        value.status!="done" && date(value.endDate)?.isBefore(today)==true
    fun selected(values:List<SiteTask>,projectId:String?,status:String?):List<SiteTask> =
        values.filter { (projectId==null || it.projectId==projectId) && (status==null || it.status==status) }
}
