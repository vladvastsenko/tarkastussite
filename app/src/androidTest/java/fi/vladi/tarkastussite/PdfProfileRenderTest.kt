package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfProfileRenderTest {
    private fun image(color:Int):String {
        val bitmap=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        try {bitmap.eraseColor(color);return ProfileImages.encode(bitmap)}
        finally {bitmap.recycle()}
    }

    private fun hasInk(bitmap:Bitmap,xs:IntRange,ys:IntRange):Boolean =
        xs.any{x->ys.any{y->val c=bitmap.getPixel(x,y);Color.red(c)<250 && Color.green(c)<250 && Color.blue(c)<250}}

    private fun green(c:Int)=Color.green(c)>200 && Color.red(c)<40 && Color.blue(c)<40
    private fun signed(c:Int)=Color.red(c)>200 && Color.green(c)<40 && Color.blue(c)>200

    @Test fun configuredLogoSideFooterAndSignatureAreRendered() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        for (logoOnLeft in listOf(false,true)) {
            val file=File.createTempFile("profile-",".pdf",context.cacheDir)
            try {
                val profile=PdfProfile(name="Test user",position="Supervisor",header="Header",footer="Footer",
                    logo=image(Color.GREEN),signature=image(Color.MAGENTA),language="en",logoLeft=logoOnLeft)
                EstimatePdf.write(file,listOf("Report body"),listOf(EstimatePdf.PhotoPage("Photo"){
                    Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.BLUE)}
                }),profile)
                PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)).use{renderer->
                    assertEquals(2,renderer.pageCount)
                    for(i in 0 until renderer.pageCount)renderer.openPage(i).use{page->
                        val bitmap=Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
                        try {
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            assertEquals("Logo belongs in the selected left corner",logoOnLeft,green(bitmap.getPixel(60,40)))
                            assertEquals("Logo belongs in the selected right corner",!logoOnLeft,green(bitmap.getPixel(530,40)))
                            assertEquals("Only final page contains signature",i==1,signed(bitmap.getPixel(55,745)))
                            assertTrue("Footer rule separates the body",hasInk(bitmap,300..305,784..786))
                            assertFalse("Footer rule has blank space above it",hasInk(bitmap,300..305,780..783))
                            assertTrue("Page numbers appear below the rule at left",hasInk(bitmap,36..65,800..812))
                            assertTrue("User footer appears below the rule",hasInk(bitmap,100..149,792..808))
                            if(Build.VERSION.SDK_INT>=35) PdfProfileTextAssertions.check(page,i)
                        } finally {bitmap.recycle()}
                    }
                }
            } finally {file.delete()}
        }
    }
}

// Keep API-35-only types out of the reflected JUnit test class on Android 8.
@androidx.annotation.RequiresApi(35)
private object PdfProfileTextAssertions {
    fun check(page:PdfRenderer.Page,index:Int) {
        val text=page.textContents.joinToString("\n"){it.text}
        assertTrue("Page numbering contains actual total", text.lines().any{it.trim()=="${index+1}/2"})
        assertTrue("Custom footer remains extractable",text.contains("Footer"))
        assertFalse("No automatic product branding",text.contains("Tarkastus Site",ignoreCase=true))
    }
}
