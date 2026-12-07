package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.FinancialEntry
import fi.vladi.tarkastussite.data.SiteTask
import fi.vladi.tarkastussite.data.WorkShift
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ProjectChartDataTest {
    private val today=LocalDate.of(2026,12,9)
    private fun entry(id:String,project:String="a",currency:String="EUR",direction:String="expense",category:String="material",date:String="2026-12-09",net:String="100.00")=
        FinancialEntry(id=id,projectId=project,direction=direction,category=category,date=date,description="Entry",counterparty="",reference="",currency=currency,net=net,vat="25.50")
    private fun task(id:String,project:String,status:String,end:String)=SiteTask(id=id,projectId=project,title=id,startDate="2026-12-01",endDate=end,status=status,progress=if(status=="done")100 else 0)
    @Test fun projectsCurrenciesAndNetAmountsRemainSeparate(){
        val e=entry("1")
        val rows=listOf(e,e,entry("2",project="b"),entry("3",currency="SEK"),entry("4",direction="income"),
            entry("5",category="labor",date="2026-12-01",net="50.00"),entry("6",net="invalid"))
        val result=ProjectChartData.calculate("a",today,emptyList(),emptyList(),rows)
        assertEquals(setOf("EUR","SEK"),result.finances.keys)
        val eur=result.finances.getValue("EUR")
        assertEquals(BigDecimal("150.00"),eur.expenses)
        assertEquals(BigDecimal("100.00"),eur.income)
        assertEquals(BigDecimal("50.00"),eur.categories[0])
        assertEquals(BigDecimal("100.00"),eur.categories[1])
        assertEquals(BigDecimal("100.00"),eur.week.last().second)
        assertEquals(3,eur.week.size)
    }
    @Test fun taskCountsAndHoursUseSelectedProjectAndCurrentWeek(){
        val tasks=listOf(task("a","a","planned","2026-12-08"),task("b","a","done","2026-12-08"),task("c","b","blocked","2026-12-08"))
        fun shift(id:String,project:String,date:String)=WorkShift(id=id,workerId=id,projectId=project,date=date,startMinute=480,endMinute=960,overnight=false,breakMinutes=30)
        val shift=shift("a","a","2026-12-09")
        val rows=listOf(shift,shift,shift("b","b","2026-12-09"),shift("c","a","2026-12-06"),shift("d","a","2026-12-10"))
        val result=ProjectChartData.calculate("a",today,tasks,rows,emptyList())
        assertEquals(listOf(1,0,0,1),result.taskCounts)
        assertEquals(1,result.overdue)
        assertEquals(listOf(0L,0L,450L),result.hours.map{it.second})
        assertTrue(result.finances.isEmpty())
        assertTrue(ProjectChartData.labelsComplete())
    }
}
