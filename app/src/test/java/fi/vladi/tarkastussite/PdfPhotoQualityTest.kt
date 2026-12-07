package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class PdfPhotoQualityTest {
    @Test fun physicalSlotsRetainAtLeast300DpiWithoutUpscaling() {
        val standard=PdfPhotoQuality.ORDINARY
        assertEquals(750 to 500,standard.rasterSize(1800,1200,180f,120f))
        assertEquals(1500 to 1000,standard.rasterSize(1800,1200,360f,240f))
        assertEquals(1800 to 1200,standard.rasterSize(1800,1200,540f,360f))
        assertEquals(1000 to 667,standard.rasterSize(1800,1200,240f,160f))
        assertEquals(120 to 80,standard.rasterSize(120,80,540f,360f))
    }

    @Test fun highAndMarkedPicturesKeepThePreviousRaster() {
        assertEquals(1800 to 1200,PdfPhotoQuality.HIGH.rasterSize(1800,1200,180f,120f))
        assertEquals(1800 to 1200,PdfPhotoQuality.ORDINARY.rasterSize(1800,1200,180f,120f,true))
        assertEquals(PdfPhotoQuality.ORDINARY,PdfPhotoQuality.read(null))
        assertEquals(PdfPhotoQuality.HIGH,PdfPhotoQuality.read("HIGH"))
    }

    @Test fun everyActiveLocaleHasQualityChoices() {
        assertTrue(Labels.names.keys.all(PdfQualityLabels::supports))
        assertNotEquals(PdfQualityLabels.get("ru").ordinary,PdfQualityLabels.get("ru").high)
    }
}
