package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ChecklistRulesTest{
    @Test fun copiesTemplateAndValidatesResults(){
        val template=ChecklistTemplate(title="Inspection",items=ChecklistRules.normalize(" Floor \n\n Door "))
        val run=ChecklistRules.create(template,"p",LocalDate.of(2026,12,6))
        assertEquals("Floor\nDoor",run.items);assertEquals("00",run.checks)
        assertTrue(ChecklistRules.valid(run.copy(checks="10")))
        assertFalse(ChecklistRules.valid(run.copy(checks="1")))
        assertFalse(ChecklistRules.valid(run.copy(checks="2x")))
        assertFalse(ChecklistRules.valid(template.copy(items="")))
        val changed=template.copy(items="Other")
        assertNotEquals(changed.items,run.items)
        val doc=ChecklistRules.document(run.copy(checks="10"),Project(id="p",clientId="c",name="A"),null,"en")
        assertTrue(doc.any{it.contains("Floor") && it.contains("Completed")})
        assertTrue(doc.any{it.contains("Door") && it.contains("Not completed")})
        assertTrue(Labels.complete())
    }
}
