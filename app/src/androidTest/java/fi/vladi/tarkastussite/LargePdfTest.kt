package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LargePdfTest {
    @Test fun fiftyPhotosAndReadback(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("large-report-",".pdf",ctx.cacheDir)
        try{
            var generated=0
            val photos=List(50){i->EstimatePdf.PhotoPage("Photo "+(i+1)){
                generated++
                Bitmap.createBitmap(800,600,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(i*4,100,150))}
            }}
            EstimatePdf.write(file,listOf("Large report"),photos)
            assertEquals(50,generated)
            val first=PdfPreviewPage.read(file,0);try{assertEquals(51,first.count)}finally{first.bitmap.recycle()}
            val last=PdfPreviewPage.read(file,50);try{assertEquals(50,last.index)}finally{last.bitmap.recycle()}
            assertTrue(file.length()>0)
        }finally{file.delete()}
    }
}
