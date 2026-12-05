package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class TaskDependenciesTest {
    private val a=SiteTask(id="a",projectId="p",title="A",startDate="2026-12-01",endDate="2026-12-03")
    private val b=a.copy(id="b",title="B",startDate="2026-12-04",endDate="2026-12-05")
    private val c=b.copy(id="c",title="C")
    private val edges=listOf(TaskDependency("b","a"),TaskDependency("c","b"))
    @Test fun validatesDependenciesAndRejectsCycles() {
        assertTrue(TaskRules.validDependencies(b,listOf("a"),listOf(a,b,c),edges))
        assertFalse(TaskRules.validDependencies(a,listOf("c"),listOf(a,b,c),edges))
        assertFalse(TaskRules.validDependencies(a,listOf("a"),listOf(a,b,c),edges))
        assertFalse(TaskRules.validDependencies(a,listOf("missing"),listOf(a,b,c),edges))
        assertFalse(TaskRules.validDependencies(a.copy(projectId="q"),emptyList(),listOf(a,b,c),edges))
        assertFalse(TaskRules.validDependencies(b,listOf("a","a"),listOf(a,b,c),edges))
    }
    @Test fun conflictsAndProgress() {
        assertFalse(TaskRules.scheduleConflict(b,listOf(a,b),edges))
        assertTrue(TaskRules.scheduleConflict(b.copy(startDate="2026-12-03"),listOf(a,b),edges))
        assertTrue(TaskRules.valid(a.copy(status="done",progress=100)))
        assertFalse(TaskRules.valid(a.copy(progress=101)))
        assertFalse(TaskRules.valid(a.copy(status="done",progress=90)))
        assertFalse(TaskRules.valid(a.copy(actualEnd="2026-12-02")))
        assertFalse(TaskRules.valid(a.copy(actualStart="2026-12-03",actualEnd="2026-12-02")))
    }
    @Test fun inclusiveTimeline() {
        val date=LocalDate.parse("2026-12-01")
        assertEquals(1L,GanttScale.span(date,date))
        assertEquals(5L,GanttScale.span(date,date.plusDays(4)))
        assertEquals(4L,GanttScale.offset(date,date.plusDays(4)))
    }
}
