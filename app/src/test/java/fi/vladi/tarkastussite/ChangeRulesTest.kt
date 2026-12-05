package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class ChangeRulesTest {
    private val project=Project(clientId="client",name="Site")
    private val estimate=Estimate(projectId=project.id,title="Estimate",date="2026-12-01")
    private val draft=ChangeOrder(estimateId=estimate.id,title="Pipe",description="Extra connection",kind="extra",date="2026-12-05",net="100",vatPercent="25.5",currency="EUR")
    private val proposed=draft.copy(status="proposed")
    private val approved=proposed.copy(status="approved",decisionDate="2026-12-06",decidedBy="Client",decisionReference="Email 1")
    @Test fun approvalsAndLocking() {
        assertTrue(ChangeRules.valid(draft))
        assertTrue(ChangeRules.transition(null,draft))
        assertTrue(ChangeRules.transition(draft,proposed))
        assertTrue(ChangeRules.valid(approved))
        assertTrue(ChangeRules.transition(proposed,approved))
        assertFalse(ChangeRules.transition(draft,approved))
        assertFalse(ChangeRules.transition(proposed,approved.copy(net="200")))
        assertFalse(ChangeRules.transition(approved,approved))
        assertFalse(ChangeRules.valid(approved.copy(decisionReference="")))
        assertFalse(ChangeRules.valid(approved.copy(decisionDate="2026-12-04")))
    }
    @Test fun signedAmountsAndStatusTotals() {
        assertEquals(BigDecimal("125.50"),ChangeRules.amount(draft)?.gross)
        assertNull(ChangeRules.amount(draft.copy(net="-100")))
        val credit=approved.copy(id="credit",kind="change",net="-20")
        assertEquals(BigDecimal("-25.10"),ChangeRules.amount(credit)?.gross)
        assertEquals(BigDecimal("100.40"),ChangeRules.total(listOf(approved,credit,draft,proposed),estimate.id,"EUR","approved").gross)
        assertEquals(BigDecimal("125.50"),ChangeRules.total(listOf(proposed,approved),estimate.id,"EUR","proposed").gross)
    }
    @Test fun documentIncludesDecisionReferenceAndStatus() {
        val text=ChangeDocument.create(estimate,approved,project,null,"en").joinToString("\n")
        assertTrue(text.contains("Approved"))
        assertTrue(text.contains("Email 1"))
        assertTrue(text.contains("not a digital signature"))
        assertTrue(text.contains("125.50 EUR"))
    }
}
