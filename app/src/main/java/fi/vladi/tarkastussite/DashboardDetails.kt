package fi.vladi.tarkastussite

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Worker count includes ongoing timers; duration totals are based on saved shifts only. */
internal data class DashboardDetails(
    val workersToday:Int,val minutesToday:Long,val minutesWeek:Long,
    val diaryToday:Int,val deliveriesToday:Int,val taskTotal:Int,val tasksDone:Int,
    val tasksActive:Int,val tasksBlocked:Int,val urgentSafety:Int,
    val upcoming:List<CalendarLinks.Deadline>,val openChecklists:Int=0
){
    companion object{
        fun calculate(s:SiteSnapshot,projectId:String?,today:LocalDate,activeTimers:List<ShiftTimer> = emptyList()):DashboardDetails{
            val ids=s.projects.filter{projectId==null || it.id==projectId}.map{it.id}.toSet()
            val monday=today.minusDays((today.dayOfWeek.value-1).toLong())
            val week=s.shifts.filter{shift->
                val date=runCatching{LocalDate.parse(shift.date)}.getOrNull()
                shift.projectId in ids && date!=null && date>=monday && date<=today && WorkTime.minutes(shift)!=null
            }.distinctBy{it.id}
            val daily=week.filter{it.date==today.toString()}
            val todayWorkers=daily.mapTo(hashSetOf()){it.workerId}
            activeTimers.filter{timer->
                !timer.stopped && timer.projectId in ids &&
                    Instant.ofEpochMilli(timer.startWall).atZone(ZoneId.of(timer.zone)).toLocalDate()==today
            }.forEach{todayWorkers.add(it.workerId)}
            val tasks=s.tasks.filter{it.projectId in ids}.distinctBy{it.id}
            val purchaseIds=s.purchases.filter{it.projectId in ids}.map{it.id}.toSet()
            val rounds=s.safetyRounds.filter{it.projectId in ids}.map{it.id}.toSet()
            val deadlines=CalendarLinks.collect(s.tasks,s.purchases,s.purchaseDeliveries,s.safetyRounds,s.safetyFindings,
                s.handovers,s.handoverDefects,s.warranties,s.warrantyEvents,s.projectAreas,s.taskAreas.associate{it.taskId to it.areaId})
                .filter{it.projectId in ids && it.date>today && it.date<=today.plusDays(7)}
            return DashboardDetails(todayWorkers.size,WorkTime.total(daily),WorkTime.total(week),
                s.diary.count{it.projectId in ids && it.date==today.toString()},
                s.purchaseDeliveries.count{it.purchaseId in purchaseIds && it.date==today.toString()},
                tasks.size,tasks.count{it.status=="done"},tasks.count{it.status=="in_progress"},tasks.count{it.status=="blocked"},
                s.safetyFindings.count{it.roundId in rounds && it.closedDate==null && it.immediateDanger},deadlines,
                s.checklistRuns.count{it.projectId in ids && it.checks.contains('0')})
        }
    }
}
