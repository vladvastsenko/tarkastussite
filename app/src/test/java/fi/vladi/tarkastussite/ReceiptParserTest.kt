package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class ReceiptParserTest {
    @Test fun finnishAndEstonian() {
        val a=ReceiptParser.parse("Kauppa\n05.12.2026\nYHTEENSÄ 125,50 EUR\nALV 25,50 EUR")
        assertEquals("2026-12-05",a.date)
        assertEquals("125.50",a.gross)
        assertEquals("25.50",a.vat)
        assertEquals("100.00",a.net)
        assertEquals("EUR",a.currency)
        val b=ReceiptParser.parse("KOKKU\n124.00 €\nKÄIBEMAKS 24.00")
        assertEquals("100.00",b.net)
    }
    @Test fun refusesAmbiguousAndIncomplete() {
        val a=ReceiptParser.parse("TOTAL 120.00 EUR\nTOTAL 130.00 EUR\nVAT 20.00")
        assertNull(a.gross); assertNull(a.net)
        val b=ReceiptParser.parse("TOTAL 120.00 EUR\nVAT 25.5%")
        assertNull(b.vat); assertNull(b.net)
        val c=ReceiptParser.parse("05.12.2026\n06.12.2026\nTOTAL 120.00 EUR\nGBP")
        assertNull(c.date); assertNull(c.currency)
        assertNull(ReceiptParser.parse("SUBTOTAL 50.00 EUR").gross)
        assertNull(ReceiptParser.parse("TOTAL 100.00\nVAT 120.00").net)
    }
    @Test fun rubleReceipts(){
        for(token in listOf("RUB","₽")){
            val a=ReceiptParser.parse("ИТОГО 120,00 "+token+"\nНДС 20,00 "+token)
            assertEquals("RUB",a.currency)
            assertEquals("100.00",a.net)
        }
        assertNull(ReceiptParser.parse("TOTAL 120.00 EUR\nНДС 20.00 ₽").currency)
    }
}
