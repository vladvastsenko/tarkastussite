package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class SafetyHistoryTest {
    private val a=SafetyRound(id="a",projectId="p",method="TR2010",date="2026-12-01",participants="A",scope="Floor")
    private val b=a.copy(id="b",date="2026-12-05")
    @Test fun historySeparatesProjectAndMethodAndRetainsMissing() {
        val counts=listOf(SafetyCount(roundId="b",zone="A",category="work",correct=9,incorrect=1))
        val h=SafetyRules.history(listOf(b,a,a.copy(id="c",method="MVR2017"),a.copy(id="d",projectId="q")),counts,"p","TR2010")
        assertEquals(listOf("a","b"),h.map{it.round.id})
        assertNull(h[0].score.percent)
        assertEquals(BigDecimal("90.0"),h[1].score.percent)
    }
    @Test fun openFindingsSortAndFilter() {
        val f=SafetyFinding(id="x",roundId="a",category="work",zone="A",description="Test",action="Fix",responsible="A",dueDate="2026-12-02",immediateDanger=false)
        val urgent=f.copy(id="y",immediateDanger=true,dueDate=a.date)
        val closed=f.copy(id="z",closedDate="2026-12-02",closureNote="OK")
        val unrelated=f.copy(id="w",roundId="other")
        assertEquals(listOf("y","x"),SafetyRules.openFindings(listOf(a,b),listOf(f,urgent,closed,unrelated),"p").map{it.id})
        assertTrue(SafetyRules.overdue(f,LocalDate.parse("2026-12-03")))
        assertFalse(SafetyRules.overdue(closed,LocalDate.parse("2026-12-03")))
    }
}
