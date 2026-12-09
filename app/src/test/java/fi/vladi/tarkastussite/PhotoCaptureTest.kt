package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class PhotoCaptureTest {
    @Test fun onlyPrivateCaptureNames(){
        assertTrue(PhotoCapture.validName("capture-01234567-89ab-cdef-0123-456789abcdef.jpg"))
        assertFalse(PhotoCapture.validName("../capture-01234567-89ab-cdef-0123-456789abcdef.jpg"))
        assertFalse(PhotoCapture.validName("backup.zip"))
        assertEquals(setOf(101,103,104,105,106,112,PhotoCapture.DEFECT),PhotoCapture.targets)
    }
}
