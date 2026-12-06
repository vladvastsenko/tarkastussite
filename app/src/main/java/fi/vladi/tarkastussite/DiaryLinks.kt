package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate

/** Read-only projection. Source modules retain ownership; diary text is never overwritten. */
internal object DiaryLinks {
    data class Day(
        val shifts:List<WorkShift>,val workerCount:Int,val minutes:Long,
        val started:List<SiteTask>,val finished:List<SiteTask>,
        val deliveries:List<Pair<PurchaseItem,PurchaseDelivery>>,
        val rounds:List<SafetyRound>,val findings:List<SafetyFinding>,val corrections:List<SafetyFinding>,
        val checklists:List<ChecklistRun> = emptyList(),val stock:List<StockMove> = emptyList()
    ){
        val empty:Boolean get()=shifts.isEmpty() && started.isEmpty() && finished.isEmpty() &&
            deliveries.isEmpty() && rounds.isEmpty() && findings.isEmpty() && corrections.isEmpty() && checklists.isEmpty() && stock.isEmpty()
    }
    fun day(projectId:String,date:LocalDate,shifts:List<WorkShift>,tasks:List<SiteTask>,
            purchases:List<PurchaseItem>,deliveries:List<PurchaseDelivery>,
            rounds:List<SafetyRound>,findings:List<SafetyFinding>,checklists:List<ChecklistRun> = emptyList(),stock:List<StockMove> = emptyList()):Day{
        val day=date.toString()
        // Match time reports: overnight shifts are attributed to the start date.
        val work=shifts.filter{it.projectId==projectId && it.date==day && WorkTime.minutes(it)!=null}
            .distinctBy{it.id}.sortedWith(compareBy<WorkShift>{it.startMinute}.thenBy{it.id})
        val projectTasks=tasks.filter{it.projectId==projectId}.distinctBy{it.id}.sortedBy{it.id}
        val purchaseById=purchases.filter{it.projectId==projectId}.associateBy{it.id}
        val actualDeliveries=deliveries.filter{it.date==day}.distinctBy{it.id}.sortedBy{it.id}.mapNotNull{d->
            purchaseById[d.purchaseId]?.let{it to d}
        }
        val projectRounds=rounds.filter{it.projectId==projectId}.associateBy{it.id}
        val dailyRounds=projectRounds.values.filter{it.date==day}.sortedBy{it.id}
        val dailyIds=dailyRounds.map{it.id}.toSet()
        val projectFindings=findings.filter{it.roundId in projectRounds}.distinctBy{it.id}.sortedBy{it.id}
        return Day(work,work.map{it.workerId}.distinct().size,WorkTime.total(work),
            projectTasks.filter{it.actualStart==day},projectTasks.filter{it.actualEnd==day},
            actualDeliveries,dailyRounds,projectFindings.filter{it.roundId in dailyIds},
            projectFindings.filter{it.closedDate==day},
            checklists.filter{it.projectId==projectId && it.date==day}.distinctBy{it.id}.sortedBy{it.id},
            stock.filter{it.projectId==projectId && it.date==day}.distinctBy{it.id}.sortedBy{it.id})
    }
}
