package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DiaryLinkReportTest{
    @Test fun explicitSelectionAndOptionalNames(){
        val date="2026-12-06"
        val shift=WorkShift(workerId="w",projectId="p",date=date,startMinute=480,endMinute=720,overnight=false,breakMinutes=15)
        val task=SiteTask(projectId="p",title="Actual work",startDate=date,endDate=date,actualStart=date)
        val item=PurchaseItem(projectId="p",supplierId="s",description="Tiles",quantity="10",unit="m2",unitCost="1",vatPercent="0",currency="EUR",date=date,expectedDate=date)
        val delivery=PurchaseDelivery(purchaseId=item.id,date=date,accepted="4",rejected="1",reference="D",receivedBy="W")
        val day=DiaryLinks.day("p",LocalDate.parse(date),listOf(shift),listOf(task),listOf(item),listOf(delivery),emptyList(),emptyList())
        val workers=listOf(Worker(id="w",name="PRIVATE NAME"))
        val suppliers=listOf(Supplier(id="s",name="Supplier"))
        fun report(groups:Set<DiaryLinkReport.Group>,names:Boolean=false)=DiaryLinkReport.sections(day,workers,suppliers,"fi",groups,names)
        assertTrue(report(emptySet()).isEmpty())
        val time=report(setOf(DiaryLinkReport.Group.TIME))
        assertEquals(1,time.size);assertEquals(2,time.single().rows.size)
        assertTrue(time.single().rows.any{it.contains("3:45")})
        assertFalse(time.single().rows.any{it.contains("PRIVATE NAME")})
        assertTrue(report(setOf(DiaryLinkReport.Group.TIME),true).single().rows.any{it.contains("PRIVATE NAME")})
        val deliveryRows=report(setOf(DiaryLinkReport.Group.DELIVERIES)).single().rows
        assertTrue(deliveryRows.single().contains("4 m2"));assertTrue(deliveryRows.single().contains("Supplier"))
        assertEquals(listOf("Actual work"),report(setOf(DiaryLinkReport.Group.TASKS)).single().rows)
        assertTrue(report(setOf(DiaryLinkReport.Group.SAFETY)).isEmpty())
    }
}
