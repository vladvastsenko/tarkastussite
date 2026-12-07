package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class PdfZoomViewportTest {
    @Test fun fitsAndCentersPortraitPageWithoutDistortion(){
        val view=PdfZoomViewport()
        view.reset(300,300,600,900)
        assertEquals(200f,view.pageWidth,0.01f)
        assertEquals(300f,view.pageHeight,0.01f)
        assertEquals(50f,view.left,0.01f)
        assertEquals(0f,view.top,0.01f)
    }

    @Test fun zoomKeepsFocusAndPanStopsAtEdge(){
        val view=PdfZoomViewport()
        view.reset(300,300,300,300)
        view.scale(2f,100f,120f)
        assertEquals(2f,view.zoom,0.01f)
        assertEquals(-100f,view.left,0.01f)
        assertEquals(-120f,view.top,0.01f)
        view.pan(-1000f,1000f)
        assertEquals(-300f,view.left,0.01f)
        assertEquals(0f,view.top,0.01f)
    }

    @Test fun clampsAndResetsBetweenPages(){
        val view=PdfZoomViewport()
        view.reset(400,200,800,400)
        view.scale(10f,200f,100f)
        assertEquals(4f,view.zoom,0.01f)
        view.scale(0.01f,200f,100f)
        assertFalse(view.zoomed)
        assertEquals(0f,view.left,0.01f)
        assertEquals(0f,view.top,0.01f)
        view.scale(2f,200f,100f)
        view.reset(400,200,400,800)
        assertFalse(view.zoomed)
        assertEquals(150f,view.left,0.01f)
    }
}
