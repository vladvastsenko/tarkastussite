package fi.vladi.tarkastussite
import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PurchaseRulesTest {
    private val v=PurchaseItem(projectId="p",supplierId="s",description="Tiles",quantity="100",unit="m²",unitCost="20",vatPercent="25.5",currency="EUR",date="2026-12-01",expectedDate="2026-12-05",status="ordered")
    private val a=PurchaseDelivery(purchaseId=v.id,date="2026-12-03",accepted="40",rejected="5",reference="1",receivedBy="A",notes="Damaged")
    @Test fun partialAndRejectedReplacement() {
        assertTrue(PurchaseRules.valid(v))
        assertTrue(PurchaseRules.validDelivery(v,a,emptyList()))
        assertEquals(BigDecimal("60"),PurchaseRules.remaining(v,listOf(a)))
        assertFalse(PurchaseRules.validDelivery(v,a.copy(accepted="60",rejected="1"),listOf(a)))
        assertTrue(PurchaseRules.validDelivery(v,a.copy(accepted="60",rejected="0"),listOf(a)))
        assertFalse(PurchaseRules.validDelivery(v,a.copy(notes=""),emptyList()))
        assertTrue(PurchaseRules.overdue(v,listOf(a),LocalDate.parse("2026-12-06")))
    }
    @Test fun lockedOrderAndTotals() {
        assertTrue(PurchaseRules.transition(v,v.copy(expectedDate="2026-12-07"),emptyList()))
        assertFalse(PurchaseRules.transition(v,v.copy(quantity="200"),emptyList()))
        assertFalse(PurchaseRules.transition(v,v.copy(status="canceled"),listOf(a)))
        assertEquals(BigDecimal("2510.00"),PurchaseRules.amounts(v)?.gross)
        assertFalse(PurchaseRules.validDelivery(v.copy(status="planned"),a,emptyList()))
    }
    @Test fun commaQuantitiesRemainExact(){
        val item=PurchaseItem(projectId="p",supplierId="s",description="Material",date="2026-12-05",expectedDate=null,quantity="2,5",unit="m",unitCost="20",vatPercent="25",currency="EUR")
        assertEquals(0,PurchaseRules.remaining(item,emptyList()).compareTo(java.math.BigDecimal("2.5")))
    }
}
