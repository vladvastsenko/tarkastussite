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
class PdfProfileRenderTest {
    @Test fun brandingOnAllPagesAndSignatureOnlyOnLastPhotoPage(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("profile-",".pdf",context.cacheDir)
        fun image(color:Int):String {
            val b=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
            try { b.eraseColor(color);return ProfileImages.encode(b) } finally {b.recycle()}
        }
        try {
            val profile=PdfProfile(name="Test user",position="Supervisor",header="Header",footer="Footer",
                logo=image(Color.GREEN),signature=image(Color.MAGENTA),language="en")
            EstimatePdf.write(file,listOf("Report body"),listOf(EstimatePdf.PhotoPage("Photo"){
                Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.BLUE)}
            }),profile)
            PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)).use{renderer->
                assertEquals(2,renderer.pageCount)
                for(i in 0 until renderer.pageCount)renderer.openPage(i).use{page->
                    val b=Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
                    try {
                        b.eraseColor(Color.WHITE)
                        page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val logo=b.getPixel(435,30)
                        assertTrue(Color.green(logo)>200 && Color.red(logo)<40 && Color.blue(logo)<40)
                        val signature=b.getPixel(45,740)
                        val signed=Color.red(signature)>200 && Color.green(signature)<40 && Color.blue(signature)>200
                        assertEquals(i==1,signed)
                    }finally{b.recycle()}
                }
            }
        }finally{file.delete()}
    }
}
