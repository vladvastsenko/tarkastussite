package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class StockRulesTest{
    @Test fun receiptsOnlyAcceptedAndNoDoubleCounting(){
        val d="2026-12-06"
        val p=PurchaseItem(projectId="p",supplierId="s",description="Tiles",quantity="20",unit="m2",unitCost="1",vatPercent="0",currency="EUR",date=d,expectedDate=d,status="ordered")
        val delivery=PurchaseDelivery(purchaseId=p.id,date=d,accepted="10",rejected="3",reference="D",receivedBy="W")
        val out=StockMove(projectId="p",material=" tiles ",unit="M2",direction="out",quantity="4.25",date=d)
        val rows=StockRules.balances(listOf(p),listOf(delivery,delivery),listOf(out))
        assertEquals("5.75",StockRules.display(rows.single().quantity))
        assertTrue(StockRules.canAppend(out,listOf(p),listOf(delivery),emptyList()))
        assertFalse(StockRules.canAppend(out.copy(quantity="11"),listOf(p),listOf(delivery),emptyList()))
        assertFalse(StockRules.canAppend(out.copy(date="2026-12-05"),listOf(p),listOf(delivery),emptyList()))
        assertFalse(StockRules.canAppend(out.copy(projectId="q"),listOf(p),listOf(delivery),emptyList()))
        assertFalse(StockRules.canAppend(out.copy(unit="kg"),listOf(p),listOf(delivery),emptyList()))
        assertFalse(StockRules.canAppend(out,listOf(p),listOf(delivery),listOf(out)))
        assertTrue(StockRules.balances(listOf(p),listOf(delivery),listOf(out),LocalDate.parse("2026-12-05")).isEmpty())
    }
    @Test fun openingStockAndBackdatedConsumption(){
        val v=StockMove(projectId="p",material="Paint",unit="l",direction="in",quantity="10",date="2026-12-01")
        val out=v.copy(id="out",direction="out",quantity="8",date="2026-12-06")
        assertTrue(StockRules.validHistory(emptyList(),emptyList(),listOf(v,out)))
        assertFalse(StockRules.canAppend(out.copy(id="earlier",date="2026-12-02",quantity="3"),emptyList(),emptyList(),listOf(v,out)))
        assertTrue(Labels.complete())
    }
}
