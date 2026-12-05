package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test

class PdfBudgetTest {
    @Test fun explicitBounds(){
        val b=PdfBudget()
        repeat(200){b.photo()}
        assertTrue(runCatching{b.photo()}.isFailure)
        repeat(1000){b.page()}
        assertTrue(runCatching{b.page()}.isFailure)
        repeat(8){b.text("x".repeat(250000))}
        assertTrue(runCatching{b.text("x")}.isFailure)
        assertTrue(runCatching{PdfBudget().text("x".repeat(250001))}.isFailure)
    }
}
