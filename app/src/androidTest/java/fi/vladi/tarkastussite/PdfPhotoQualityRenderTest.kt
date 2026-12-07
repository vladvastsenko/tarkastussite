package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class PdfPhotoQualityRenderTest {
    @Test fun fortyEightPhotosKeepPageGeometryAndPrintCoverage() {
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val normal=File.createTempFile("photo-standard",".pdf",cache)
        val high=File.createTempFile("photo-high",".pdf",cache)
        try {
            write(normal,PdfPhotoQuality.ORDINARY)
            write(high,PdfPhotoQuality.HIGH)
            println("Site 48-photo synthetic PDF: standard=${normal.length()}, high=${high.length()}")
            assertTrue(normal.length() < high.length())
            for (file in listOf(normal,high)) for (index in listOf(0,1,2,47)){
                val page=PdfPreviewPage.read(file,index)
                try {
                    assertEquals(48,page.count)
                    assertEquals(index,page.index)
                    // Same fit, margin, and marker location irrespective of raster dimensions.
                    fun at(x:Int,y:Int)=page.bitmap.getPixel(x*page.bitmap.width/595,y*page.bitmap.height/842)
                    assertEquals(Color.WHITE,at(15,100))
                    assertTrue(Color.red(at(44,55))>200 && Color.green(at(44,55))<45)
                    assertEquals(Color.WHITE,at(575,100))
                } finally {page.bitmap.recycle()}
            }
        } finally {normal.delete();high.delete()}
    }

    private fun write(file:File,quality:PdfPhotoQuality) {
        val document=PdfDocument()
        try {
            val texture=IntArray(1400*1050)
            for(index in 0 until 48) {
                val source=Bitmap.createBitmap(1400,1050,Bitmap.Config.ARGB_8888)
                try {
                    val random=Random(index+27)
                    for(k in texture.indices){
                        val grain=random.nextInt(75)
                        texture[k]=Color.rgb(100+grain,110+grain,130+grain)
                    }
                    source.setPixels(texture,0,1400,0,0,1400,1050)
                    val page=document.startPage(PdfDocument.PageInfo.Builder(595,842,index+1).create())
                    val width=when(index%3){0->130f;1->240f;else->523f}
                    val dest=RectF(36f,48f,36f+width,48f+width*.75f)
                    val drawn=quality.draw(page.canvas,source,dest,preserveDetail=index%8==0)
                    try {
                        page.canvas.drawRect(40f,51f,48f,60f,Paint().apply{color=Color.RED})
                        page.canvas.drawText("Photo ${index+1}",36f,30f,Paint())
                        document.finishPage(page)
                    } finally { if(drawn!==source)drawn.recycle() }
                } finally {source.recycle()}
            }
            file.outputStream().use{document.writeTo(it)}
        } finally {document.close()}
    }
}
