package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import org.junit.Assert.*
import org.junit.Test

class HandoverEvidenceTest {
    private val h=Handover(projectId="p",title="Inspection",date="2026-12-01",participants="A",scope="Room")
    private val d=HandoverDefect(handoverId=h.id,location="Room",description="Door",action="Adjust",responsible="B",dueDate=null)
    @Test fun evidenceLocks(){
        assertTrue(HandoverEvidence.editable(h,d,"before"))
        assertTrue(HandoverEvidence.editable(h,d,"after"))
        assertFalse(HandoverEvidence.editable(h,d,"other"))
        val final=h.copy(decision="reserved")
        assertFalse(HandoverEvidence.editable(final,d,"before"))
        assertTrue(HandoverEvidence.editable(final,d,"after"))
        assertFalse(HandoverEvidence.editable(final,d.copy(closedDate="2026-12-05"),"after"))
        assertFalse(HandoverEvidence.editable(h,d.copy(handoverId="other"),"before"))
    }
}
