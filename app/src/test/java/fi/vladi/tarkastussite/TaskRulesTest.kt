package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.SiteTask
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class TaskRulesTest {
    private val task=SiteTask(projectId="p",title="Install pipes",startDate="2026-12-01",endDate="2026-12-05")
    @Test fun validatesRangeAndStatus() {
        assertTrue(TaskRules.valid(task))
        assertTrue(TaskRules.valid(task.copy(endDate=task.startDate)))
        assertFalse(TaskRules.valid(task.copy(endDate="2026-11-30")))
        assertFalse(TaskRules.valid(task.copy(startDate="2026-02-29")))
        assertFalse(TaskRules.valid(task.copy(status="unknown")))
        assertFalse(TaskRules.valid(task.copy(title=" ")))
    }
    @Test fun overdueAndFilters() {
        val day=LocalDate.parse("2026-12-06")
        assertTrue(TaskRules.overdue(task,day))
        assertFalse(TaskRules.overdue(task.copy(status="done",progress=100),day))
        assertFalse(TaskRules.overdue(task,day.minusDays(1)))
        assertEquals(listOf(task),TaskRules.selected(listOf(task),"p","planned"))
        assertTrue(TaskRules.selected(listOf(task),"p","done").isEmpty())
    }
}
