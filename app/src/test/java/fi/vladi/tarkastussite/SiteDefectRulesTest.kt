package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.SiteDefect
import fi.vladi.tarkastussite.data.SiteDefectRules
import org.junit.Assert.*
import org.junit.Test

class SiteDefectRulesTest {
    @Test fun siteDefectHasLocalizedGroupAndOnlyValidatedFindings(){
        assertTrue(SiteDefectLabels.complete())
        assertEquals("Дефекты и нарушения",Labels.text("ru",SiteDefectLabels.TITLE))
        val row=SiteDefect(projectId="p",workerId="w",kind="violation",date="2026-12-08",
            location="Room 2",description="Fixture finding",dueDate="2026-12-12")
        assertTrue(SiteDefectRules.valid(row))
        assertTrue(SiteDefectRules.valid(row.copy(workerId=null,kind="defect",closedDate="2026-12-08")))
        assertFalse(SiteDefectRules.valid(row.copy(kind="unknown")))
        assertFalse(SiteDefectRules.valid(row.copy(description="   ")))
        assertFalse(SiteDefectRules.valid(row.copy(date="2026-02-31")))
        assertFalse(SiteDefectRules.valid(row.copy(dueDate="2026-12-07")))
    }
}
