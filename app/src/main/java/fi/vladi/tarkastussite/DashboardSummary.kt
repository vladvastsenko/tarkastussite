package fi.vladi.tarkastussite

import java.time.LocalDate

internal data class DashboardSummary(val projects:Int,val overdueTasks:Int,val openSafety:Int,val overduePurchases:Int,val openHandover:Int,val openWarranty:Int) {
    companion object {
        fun calculate(s:SiteSnapshot,projectId:String?,today:LocalDate):DashboardSummary {
            val ids=s.projects.filter{projectId==null || it.id==projectId}.map{it.id}.toSet()
            val safety=s.safetyRounds.filter{it.projectId in ids}.map{it.id}.toSet()
            val handovers=s.handovers.filter{it.projectId in ids}.map{it.id}.toSet()
            val warranties=s.warranties.filter{it.projectId in ids}.map{it.id}.toSet()
            val deliveries=s.purchaseDeliveries.groupBy{it.purchaseId}
            return DashboardSummary(ids.size,
                s.tasks.count{it.projectId in ids && TaskRules.overdue(it,today)},
                s.safetyFindings.count{it.roundId in safety && it.closedDate==null},
                s.purchases.count{it.projectId in ids && PurchaseRules.overdue(it,deliveries[it.id].orEmpty(),today)},
                s.handoverDefects.count{it.handoverId in handovers && it.closedDate==null},
                s.warrantyEvents.count{it.warrantyId in warranties && it.closedDate==null})
        }
    }
}
