package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class EstimateMathTest {
    private val project=Project(clientId="c",name="Site")
    private val e=Estimate(projectId=project.id,title="Renovation",date="2026-12-05")
    private val line=EstimateLine(estimateId=e.id,description="Pipes",category="material",quantity="2.5",unit="m",costPerUnit="20",markupPercent="25",vatPercent="25.5")
    @Test fun exactDecimalAndRounding() {
        val a=requireNotNull(EstimateMath.amounts(line))
        assertEquals(BigDecimal("50.00"),a.cost)
        assertEquals(BigDecimal("62.50"),a.net)
        assertEquals(BigDecimal("15.94"),a.vat)
        assertEquals(BigDecimal("78.44"),a.gross)
        assertEquals(BigDecimal("12.50"),a.profit)
        assertEquals(BigDecimal("0.125"),EstimateMath.decimal("0,125"))
        assertEquals(BigDecimal("16"),requireNotNull(EstimateMath.amounts(line,"ISK")).vat)
    }
    @Test fun validation() {
        assertTrue(EstimateMath.valid(e))
        assertFalse(EstimateMath.valid(e.copy(validUntil="2026-12-04")))
        assertNull(EstimateMath.amounts(line.copy(quantity="0")))
        assertNull(EstimateMath.amounts(line.copy(vatPercent="101")))
        assertNull(EstimateMath.amounts(line.copy(costPerUnit="-1")))
        assertNull(EstimateMath.decimal("1e3"))
    }
    @Test fun customerDocumentDoesNotContainInternalCostOrMarkup() {
        val offer=EstimateDocument.create(e,listOf(line),project,null,"en",true).joinToString("\n")
        val internal=EstimateDocument.create(e,listOf(line),project,null,"en",false).joinToString("\n")
        assertTrue(offer.contains("78.44 EUR"))
        assertFalse(offer.contains("50.00 EUR"))
        assertFalse(offer.contains("Markup"))
        assertFalse(offer.contains("Estimated profit"))
        assertTrue(internal.contains("50.00 EUR"))
        assertTrue(internal.contains("Estimated profit"))
    }
    @Test fun rublesAndDefaultCurrency(){
        assertEquals("RUB",EstimateMath.defaultCurrency("RUB"))
        assertEquals("EUR",EstimateMath.defaultCurrency(null))
        assertEquals("EUR",EstimateMath.defaultCurrency("INVALID"))
        assertTrue(EstimateMath.valid(e.copy(currency="RUB")))
        assertEquals(BigDecimal("78.44"),EstimateMath.amounts(line,"RUB")?.gross)
        assertEquals("78.44 RUB",EstimateMath.money(BigDecimal("78.44"),"RUB"))
    }
}
