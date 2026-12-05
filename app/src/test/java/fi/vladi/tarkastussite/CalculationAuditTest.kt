package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class CalculationAuditTest {
    private val project=Project(clientId="c",name="Site")
    @Test fun allCurrenciesAndLanguages(){
        val e=Estimate(projectId=project.id,title="Estimate",date="2026-12-05")
        val line=EstimateLine(estimateId=e.id,description="Tile",category="material",quantity="2,5",unit="m²",costPerUnit="20,00",markupPercent="25",vatPercent="25,5")
        for(currency in EstimateMath.currencies){
            val a=requireNotNull(EstimateMath.amounts(line,currency))
            assertEquals(EstimateMath.scale(currency),a.net.scale())
            assertEquals(EstimateMath.scale(currency),a.vat.scale())
            assertEquals(a.net+a.vat,a.gross)
            assertEquals(a.net-a.cost,a.profit)
            val v=e.copy(currency=currency)
            for(lang in Labels.names.keys){
                val doc=EstimateDocument.create(v,listOf(line),project,null,lang,true).joinToString("\n")
                assertTrue("$currency / $lang",doc.contains(EstimateMath.money(a.gross,currency)))
            }
        }
    }
    @Test fun decimalCommaInFinanceReport(){
        val v=FinancialEntry(projectId=project.id,direction="expense",category="material",date="2026-12-05",description="Material",counterparty="",reference="",currency="EUR",net="12,50",vat="3,19")
        assertTrue(FinanceMath.valid(v))
        assertEquals(BigDecimal("15.69"),FinanceMath.balance(listOf(v),project.id,"EUR").expense.gross)
        for(lang in Labels.names.keys){
            val doc=FinanceDocument.create(project,"EUR",listOf(v),null,emptyList(),emptyList(),lang).joinToString("\n")
            assertTrue(doc.contains("15.69 EUR"))
        }
        assertNull(FinanceMath.money("1.01","ISK"))
        assertNull(FinanceMath.money("1","XXX"))
        assertTrue(runCatching{FinanceMath.balance(listOf(v.copy(direction="invalid")),project.id,"EUR")}.isFailure)
    }
    @Test fun localeIndependentFormats(){
        val original=java.util.Locale.getDefault()
        try{
            for(tag in listOf("fi-FI","ru-RU","tr-TR","ar-EG","de-DE","en-GB")){
                java.util.Locale.setDefault(java.util.Locale.forLanguageTag(tag))
                assertEquals(BigDecimal("1.25"),EstimateMath.decimal("1,25"))
                assertEquals("1.25 EUR",EstimateMath.money(BigDecimal("1.25"),"EUR"))
                assertEquals("08:05",WorkTime.formatTime(485))
                assertEquals("25:10",WorkTime.formatDuration(1510))
            }
        }finally{java.util.Locale.setDefault(original)}
    }
}
