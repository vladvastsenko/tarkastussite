package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.WorkShift
import java.time.LocalDate
import java.util.Locale

internal object WorkTime {
    fun parseTime(value: String): Int? {
        if (!value.matches(Regex("[0-9]{2}:[0-9]{2}"))) return null
        val (h,m)=value.split(":").map(String::toInt)
        return if(h in 0..23 && m in 0..59) h*60+m else null
    }
    fun parseDuration(value:String):Int? {
        val parts=Regex("([0-9]{1,2}):([0-5][0-9])").matchEntire(value) ?: return null
        val minutes=parts.groupValues[1].toInt()*60+parts.groupValues[2].toInt()
        return minutes.takeIf{it in 1..1440}
    }
    fun formatTime(minute: Int): String = String.format(Locale.ROOT,"%02d:%02d",minute/60,minute%60)
    fun formatDuration(minutes: Long): String = String.format(Locale.ROOT,"%d:%02d",minutes/60,minutes%60)
    fun minutes(value: WorkShift): Int? {
        if(!value.date.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) || runCatching { LocalDate.parse(value.date) }.isFailure || value.startMinute !in 0..1439 || value.endMinute !in 0..1439) return null
        val duration=value.endMinute-value.startMinute+if(value.overnight) 1440 else 0
        if(duration !in 1..1440 || value.breakMinutes !in 0 until duration) return null
        return duration-value.breakMinutes
    }
    private fun interval(value: WorkShift): Pair<Long,Long> {
        val day=LocalDate.parse(value.date).toEpochDay()*1440L
        return (day+value.startMinute) to (day+value.endMinute+if(value.overnight) 1440 else 0)
    }
    fun overlaps(a: WorkShift,b: WorkShift): Boolean {
        val (startA,endA)=interval(a); val (startB,endB)=interval(b)
        return startA<endB && startB<endA
    }
    fun selected(values: List<WorkShift>,projectId: String?,workerId: String?,from: LocalDate?,to: LocalDate?): List<WorkShift> =
        values.filter { (projectId==null || it.projectId==projectId) && (workerId==null || it.workerId==workerId) &&
            (from==null || !LocalDate.parse(it.date).isBefore(from)) && (to==null || !LocalDate.parse(it.date).isAfter(to)) }
    fun total(values: List<WorkShift>): Long = values.sumOf { requireNotNull(minutes(it)).toLong() }
}
