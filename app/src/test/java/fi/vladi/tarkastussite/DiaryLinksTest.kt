package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DiaryLinksTest {
    @Test fun dayUsesOnlyActualProjectRecordsAndCountsUniqueWorkers(){
        val date="2026-12-06"
        val shift=WorkShift(workerId="w",projectId="p",date=date,startMinute=480,endMinute=720,overnight=false,breakMinutes=15)
        val second=shift.copy(id="second",startMinute=780,endMinute=1020,breakMinutes=0)
        val task=SiteTask(projectId="p",title="Actual",startDate=date,endDate=date,actualStart=date,actualEnd=date)
        val planned=task.copy(id="planned",title="Planned",actualStart=null,actualEnd=null)
        val item=PurchaseItem(projectId="p",supplierId="s",description="Tiles",quantity="10",unit="m2",unitCost="1",vatPercent="0",currency="EUR",date=date,expectedDate=date)
        val delivery=PurchaseDelivery(purchaseId=item.id,date=date,accepted="4",rejected="1",reference="D",receivedBy="W")
        val round=SafetyRound(projectId="p",method="TR",date=date,participants="",scope="")
        val previous=round.copy(id="previous",date="2026-12-05")
        val finding=SafetyFinding(roundId=round.id,category="x",zone="A",description="Finding",action="Fix",responsible="",dueDate=null,immediateDanger=false)
        val corrected=finding.copy(id="corrected",roundId=previous.id,closedDate=date)
        val result=DiaryLinks.day("p",LocalDate.parse(date),
            listOf(shift,shift,second,shift.copy(id="other",projectId="other"),shift.copy(id="night",date="2026-12-05",startMinute=1320,endMinute=120,overnight=true)),
            listOf(task,planned,task.copy(id="other",projectId="other")),
            listOf(item,item.copy(id="other",projectId="other")),
            listOf(delivery,delivery.copy(id="other",purchaseId="other"),delivery.copy(id="tomorrow",date="2026-12-07")),
            listOf(round,previous,round.copy(id="other",projectId="other")),
            listOf(finding,corrected,finding.copy(id="other",roundId="other")))
        assertEquals(1,result.workerCount);assertEquals(465L,result.minutes)
        assertEquals(listOf(shift,second),result.shifts)
        assertEquals(listOf(task),result.started);assertEquals(listOf(task),result.finished)
        assertEquals(listOf(item to delivery),result.deliveries)
        assertEquals(listOf(round),result.rounds);assertEquals(listOf(finding),result.findings)
        assertEquals(listOf(corrected),result.corrections)
        assertFalse(result.empty)
    }
    @Test fun emptyDayAndAllLocales(){
        assertTrue(DiaryLinks.day("p",LocalDate.of(2026,12,6),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList()).empty)
        assertTrue(DiaryLinkLabels.complete())
    }
}
