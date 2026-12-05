package fi.vladi.tarkastussite
import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class HandoverRulesTest {
    private val h=Handover(projectId="p",title="Inspection",date="2026-12-01",participants="A / B",scope="Floor")
    private val f=HandoverDefect(handoverId=h.id,location="A",description="Door",action="Adjust",responsible="B",dueDate="2026-12-05")
    private val final=h.copy(decision="reserved",decisionDate="2026-12-02",decidedBy="A",decisionReference="Minutes")
    @Test fun decisionsAndDates() {
        assertTrue(HandoverRules.valid(final))
        assertTrue(HandoverRules.transition(h,final,listOf(f)))
        assertFalse(HandoverRules.transition(h,final.copy(decision="accepted"),listOf(f)))
        assertFalse(HandoverRules.transition(h,final,emptyList()))
        assertTrue(HandoverRules.transition(h,final.copy(decision="accepted"),emptyList()))
        assertFalse(HandoverRules.transition(final,final,emptyList()))
        assertFalse(HandoverRules.valid(final.copy(decisionReference="")))
    }
    @Test fun followUpCannotChangeOriginalDefect() {
        val closed=f.copy(closedDate="2026-12-05",verifiedBy="A",closureNote="Checked")
        assertTrue(HandoverRules.validDefect(final,closed))
        assertTrue(HandoverRules.defectTransition(final,f,closed))
        assertFalse(HandoverRules.defectTransition(final,f,closed.copy(description="Changed")))
        assertFalse(HandoverRules.defectTransition(final,closed,f))
        assertFalse(HandoverRules.defectTransition(final,null,f))
        assertEquals(true,HandoverRules.openAtDecision(final,closed))
        assertTrue(HandoverRules.overdue(f,LocalDate.parse("2026-12-06")))
    }
}
