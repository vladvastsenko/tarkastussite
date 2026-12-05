package fi.vladi.tarkastussite
import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class WarrantyRulesTest {
    private val w=Warranty(projectId="p",title="Doors",scope="Floor 1",provider="Contractor",reference="Contract",startDate="2026-12-01",endDate="2028-12-01")
    private val e=WarrantyEvent(warrantyId=w.id,kind="claim",date="2028-12-05",location="A",description="Door",responsible="B",action="Adjust",dueDate="2028-12-10")
    @Test fun contractDatesAndLateClaims() {
        assertTrue(WarrantyRules.valid(w))
        assertFalse(WarrantyRules.valid(w.copy(endDate="2026-11-30")))
        assertEquals(0,WarrantyRules.period(w,LocalDate.parse("2026-11-30")))
        assertEquals(1,WarrantyRules.period(w,LocalDate.parse("2028-12-01")))
        assertEquals(2,WarrantyRules.period(w,LocalDate.parse("2028-12-02")))
        assertTrue(WarrantyRules.validEvent(w,e))
    }
    @Test fun verifiedClosureAndOverdue() {
        val closed=e.copy(closedDate="2028-12-10",verifiedBy="A",closureNote="Checked")
        assertTrue(WarrantyRules.validEvent(w,closed))
        assertTrue(WarrantyRules.transition(e,closed))
        assertFalse(WarrantyRules.transition(closed,e))
        assertFalse(WarrantyRules.validEvent(w,closed.copy(verifiedBy="")))
        assertTrue(WarrantyRules.overdue(e,LocalDate.parse("2028-12-11")))
        assertFalse(WarrantyRules.overdue(closed,LocalDate.parse("2028-12-11")))
    }
}
