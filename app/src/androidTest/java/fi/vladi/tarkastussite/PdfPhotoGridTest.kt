package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfPhotoGridTest {
    @Test fun gridNeverDropsOrSplitsAnOverflowingPhoto(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("photo-grid",".pdf",ctx.cacheDir)
        try{
            for(count in PdfLayoutOptions.counts){
                val loaded=mutableListOf<Int>()
                val photos=List(10){i->EstimatePdf.PhotoPage("Photo "+(i+1)){
                    loaded.add(i)
                    Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.BLUE)}
                }}
                EstimatePdf.write(file,listOf("Report"),photos,PdfProfile(photoCount=count))
                assertEquals((0 until 10).toList(),loaded)
                PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)).use{
                    assertEquals(1+(10+count-1)/count,it.pageCount)
                }
            }
        }finally{file.delete()}
    }

    @Test fun longCaptionsReduceCountWithoutDroppingAnyPhoto(){
        val photos=List(9){EstimatePdf.PhotoPage("Long caption ".repeat(30)){error("Planning must not decode photos")}}
        val planned=PdfPhotoGrid.plan(photos,0,9,230f,550f)
        assertTrue(planned.isNotEmpty())
        assertTrue(planned.size<9)
        assertEquals((0 until planned.size).toList(),planned.map{it.index})
        assertTrue(planned.all{it.y+it.height<=550.01f})
    }
}
