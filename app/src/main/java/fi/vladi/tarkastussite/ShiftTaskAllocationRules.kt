package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.ShiftTaskTime
import fi.vladi.tarkastussite.data.WorkShift

internal object ShiftTaskAllocationRules {
    const val MAX_TASK_TITLE=1000

    /** A single task follows the shift total. Multiple tasks require an explicit, balanced split. */
    fun corrected(shift:WorkShift,rows:List<ShiftTaskTime>,minutes:List<Int?>):List<ShiftTaskTime>? {
        val total=WorkTime.minutes(shift) ?: return null
        if(rows.isEmpty() || (rows.size>1 && minutes.size!=rows.size))return null
        val updated=rows.mapIndexed{i,row->
            row.copy(minutes=if(rows.size==1)total else minutes[i] ?: return null)
        }
        return runCatching { requireValid(shift,updated); updated }.getOrNull()
    }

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
