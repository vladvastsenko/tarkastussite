package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class FinanceMathTest {
    private val v=FinancialEntry(projectId="p",direction="income",category="labor",date="2026-12-05",description="Payment",counterparty="Client",reference="1",currency="EUR",net="1000",vat="255")
    @Test fun separatesCurrenciesAndProjects() {
        val expense=v.copy(id="expense",direction="expense",net="600",vat="153")
        val a=FinanceMath.balance(listOf(v,expense,v.copy(projectId="q"),v.copy(currency="SEK")),"p","EUR")
        assertEquals(BigDecimal("400.00"),a.net)
        assertEquals(BigDecimal("502.00"),a.gross)
        assertEquals(BigDecimal("40.00"),a.margin)
        assertNull(FinanceMath.balance(emptyList(),"p","EUR").margin)
    }
    @Test fun validatesAmounts() {
        assertTrue(FinanceMath.valid(v))
        assertFalse(FinanceMath.valid(v.copy(net="1.001")))
        assertFalse(FinanceMath.valid(v.copy(net="-1")))
        assertFalse(FinanceMath.valid(v.copy(vat="1001")))
        assertFalse(FinanceMath.valid(v.copy(date="2026-02-29")))
        assertFalse(FinanceMath.valid(v.copy(direction="other")))
    }
}
