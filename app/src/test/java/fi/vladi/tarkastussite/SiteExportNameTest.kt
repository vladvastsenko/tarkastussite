package fi.vladi.tarkastussite

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class SiteExportNameTest {
    private val date=LocalDate.of(2026,12,9)

    @Test fun timeUsesObjectLocalizedTitleDateAndCorrectExtension() {
        val title=Labels.text("ru",42)
        assertEquals("Объект_Учёт времени_2026-12-09.pdf",SiteExportName.create("Объект",title,date))
        assertEquals("Объект_Учёт времени_2026-12-09.xlsx",SiteExportName.create("Объект",title,date,"xlsx"))
    }

    @Test fun oneWorkdayUsesTheRecordedDateAndMixedDaysUseTheExportDate() {
        assertEquals(date.minusDays(1),SiteExportName.singleDay(listOf("2026-12-08","2026-12-08"),date))
        assertEquals(date,SiteExportName.singleDay(listOf("2026-12-07","2026-12-08"),date))
    }

    @Test fun stripsSeparatorsAndKeepsUnicodeAndExtensionAcrossDestinations() {
        val renamed=SiteExportName.create("  Espoo / Talo\u202e ", "Työaika", date)
        assertEquals("Espoo - Talo_Työaika_2026-12-09.pdf",renamed)
        val longName=SiteExportName.create("🧱".repeat(90),"Ж".repeat(90),date)
        assertEquals(longName,SiteExportName.pdfCopy(longName))
        assertTrue(longName.toByteArray().size < 225)
        assertFalse(SiteExportName.validSharedPdfName("../foreign.pdf"))
    }

    @Test fun onlyAnActualDuplicateAddsAReadableNumber() {
        val base=SiteExportName.create("House","Diary",date)
        assertEquals(base,SiteExportName.availablePdfName(base){false})
        assertEquals("House_Diary_2026-12-09 (3).pdf",SiteExportName.availablePdfName(base){
            it==base || it=="House_Diary_2026-12-09 (2).pdf"
        })
    }
}
