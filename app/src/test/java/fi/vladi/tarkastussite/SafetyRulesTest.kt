package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class SafetyRulesTest {
    private val round=SafetyRound(projectId="p",method="TR2010",date="2026-12-05",participants="A / B",scope="Floor 1")
    private val a=SafetyCount(roundId=round.id,zone="A",category="work",correct=90,incorrect=10)
    @Test fun weightedIndexAndEmpty() {
        val b=a.copy(zone="B",correct=1,incorrect=9)
        assertEquals(BigDecimal("82.7"),SafetyRules.score(listOf(a,b)).percent)
        assertNull(SafetyRules.score(emptyList()).percent)
        assertEquals(BigDecimal("100.0"),SafetyRules.score(listOf(a.copy(incorrect=0))).percent)
    }
    @Test fun separateMethodsAndValidCounts() {
        assertTrue(SafetyRules.valid(round))
        assertEquals(7,SafetyRules.categories("TR2010").size)
        assertEquals(5,SafetyRules.categories("MVR2017").size)
        assertTrue(SafetyRules.validCount(round,a))
        assertFalse(SafetyRules.validCount(round,a.copy(correct=-1)))
        assertFalse(SafetyRules.validCount(round,a.copy(category="traffic")))
    }
    @Test fun correctionAndImmediateDanger() {
        val f=SafetyFinding(roundId=round.id,category="fall",zone="A",description="Guardrail missing",action="Secure area and correct",responsible="A",dueDate=round.date,immediateDanger=true)
        assertTrue(SafetyRules.validFinding(round,f))
        assertFalse(SafetyRules.validFinding(round,f.copy(dueDate="2026-12-06")))
        assertFalse(SafetyRules.validFinding(round,f.copy(closedDate=round.date)))
        assertTrue(SafetyRules.validFinding(round,f.copy(closedDate=round.date,closureNote="Verified")))
    }
}
