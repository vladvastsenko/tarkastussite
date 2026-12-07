package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.FinancialEntry
import fi.vladi.tarkastussite.data.Project
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DashboardExpensesTest {
    private val today=LocalDate.of(2026,12,7)
    private val a=Project(id="a",clientId="c",name="A",street="1")
    private val b=Project(id="b",clientId="c",name="B",street="2")
    private val c=Project(id="c",clientId="c",name="No expenses")
    private fun entry(project:String,date:LocalDate=today,currency:String="EUR",net:String="100.00",vat:String="25.50",direction:String="expense")=
        FinancialEntry(projectId=project,date=date.toString(),currency=currency,net=net,vat=vat,direction=direction,
            category="material",description="Entry",counterparty="",reference="")

    @Test fun expensesUseActualDatesGrossTotalsAndDistinctCurrencies() {
        val entries=listOf(entry("b"),entry("a"),entry("a",net="12.00",vat="3.00"),entry("a",today.minusDays(1)),
            entry("a",currency="SEK",net="5.00",vat="1.00"),entry("c",direction="income"),
            entry("missing"),entry("a",net="broken"))
        val projects=listOf(b,c,a)
        val totals=DashboardExpenses.calculate(projects,entries,today,null)
        assertEquals(mapOf("EUR" to BigDecimal("266.00"),"SEK" to BigDecimal("6.00")),totals.today)
        assertEquals(listOf("a","b"),totals.projects.map{it.project.id})
        assertEquals(BigDecimal("266.00"),totals.projects.first().totals["EUR"])
        assertEquals(BigDecimal("125.50"),totals.projects.last().totals["EUR"])
        val scoped=DashboardExpenses.calculate(projects,entries,today,"a")
        assertEquals(mapOf("EUR" to BigDecimal("140.50"),"SEK" to BigDecimal("6.00")),scoped.today)
        assertEquals(totals.projects,scoped.projects)
    }

    @Test fun emptyOrIncomeOnlyShowsNoExpenseAndAllSiteLocalesHaveLabels(){
        assertTrue(DashboardExpenseLabels.complete())
        val result=DashboardExpenses.calculate(listOf(a),listOf(entry("a",direction="income")),today,"a")
        assertTrue(result.today.isEmpty())
        assertTrue(result.projects.isEmpty())
    }
}
