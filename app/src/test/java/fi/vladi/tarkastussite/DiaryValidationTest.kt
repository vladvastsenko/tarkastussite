package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class DiaryValidationTest {
    @Test fun validatesDatesAndCounts() {
        assertTrue(DiaryValidation.valid("2026-12-05","0",emptyList()))
        assertTrue(DiaryValidation.valid("2024-02-29","",listOf("Delivery")))
        assertFalse(DiaryValidation.valid("2026-02-29","1",listOf("Work")))
        assertFalse(DiaryValidation.valid("2026-12-05","-1",listOf("Work")))
        assertFalse(DiaryValidation.valid("2026-12-05","100001",listOf("Work")))
        assertFalse(DiaryValidation.valid("2026-12-05","",listOf(" ")))
    }
}
