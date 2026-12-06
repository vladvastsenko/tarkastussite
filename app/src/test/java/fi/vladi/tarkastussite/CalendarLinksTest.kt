package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CalendarLinksTest{
    @Test fun liveDeadlinesExcludeCompletedAndCanceledRecords(){
        val d="2026-12-06"
        val task=SiteTask(projectId="p",title="Tiles",startDate=d,endDate=d)
        val order=PurchaseItem(projectId="p",supplierId="s",description="Tiles",quantity="10",unit="m2",unitCost="1",vatPercent="0",currency="EUR",date=d,expectedDate=d,status="ordered")
        val full=order.copy(id="full")
        val delivery=PurchaseDelivery(purchaseId=full.id,date=d,accepted="10",rejected="0",reference="D",receivedBy="W")
        val round=SafetyRound(projectId="p",method="TR",date=d,participants="",scope="")
        val finding=SafetyFinding(roundId=round.id,category="x",zone="A",description="Guardrail",action="Fix",responsible="",dueDate=d,immediateDanger=false)
        val h=Handover(projectId="p",title="Inspection",date=d,participants="",scope="")
        val defect=HandoverDefect(handoverId=h.id,location="A",description="Door",action="Fix",responsible="",dueDate=d)
        val w=Warranty(projectId="other",title="Warranty",scope="",provider="",reference="",startDate=d,endDate="2027-12-06")
        val e=WarrantyEvent(warrantyId=w.id,kind="inspection",date=d,location="A",description="Review",responsible="",action="",dueDate=d)
        val rows=CalendarLinks.collect(listOf(task,task,task.copy(id="done",status="done",progress=100)),listOf(order,full,order.copy(id="cancel",status="canceled")),listOf(delivery),
            listOf(round),listOf(finding,finding.copy(id="closed",closedDate=d)),listOf(h),listOf(defect),listOf(w),listOf(e))
        assertEquals(10,rows.size)
        assertEquals(rows.size,rows.map{it.key}.distinct().size)
        assertEquals(9,rows.count{it.date==LocalDate.parse(d)})
        assertEquals(1,rows.count{it.kind==CalendarLinks.Kind.DELIVERY})
        assertEquals(round.id,rows.single{it.kind==CalendarLinks.Kind.SAFETY_DUE}.parentId)
        assertEquals("other",rows.single{it.kind==CalendarLinks.Kind.WARRANTY_DUE}.projectId)
        assertTrue(rows.none{it.sourceId in setOf("done","full","cancel","closed")})
    }
    @Test fun movedDateAndInvalidDateAreNotDuplicated(){
        val task=SiteTask(projectId="p",title="Work",startDate="bad",endDate="2026-12-08",status="in_progress")
        val rows=CalendarLinks.collect(listOf(task),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList())
        assertEquals(LocalDate.of(2026,12,8),rows.single().date)
        assertEquals(CalendarLinks.Kind.TASK_END,rows.single().kind)
    }
}
