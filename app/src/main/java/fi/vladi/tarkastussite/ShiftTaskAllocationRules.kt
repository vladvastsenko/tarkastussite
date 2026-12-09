package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.ShiftTaskTime
import fi.vladi.tarkastussite.data.WorkShift

internal object ShiftTaskAllocationRules {
    const val MAX_TASK_TITLE=1000

    fun requireValid(shift:WorkShift, rows:List<ShiftTaskTime>) {
        val total=requireNotNull(WorkTime.minutes(shift))
        require(rows.size in 1..total)
        require(rows.map{it.ordinal}.sorted()==rows.indices.toList())
        require(rows.all{
            it.shiftId==shift.id && it.minutes in 1..total &&
                if(it.taskId==null) it.taskTitle.isEmpty()
                else it.taskId.isNotBlank() && it.taskId.length<=200 &&
                    it.taskTitle.isNotBlank() && it.taskTitle.length<=MAX_TASK_TITLE
        })
        require(rows.sumOf{it.minutes}==total)
    }
}
