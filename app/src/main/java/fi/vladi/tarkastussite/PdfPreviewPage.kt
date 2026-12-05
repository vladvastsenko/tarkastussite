package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File

/** Open and close a renderer on the worker for each request; UI owns only the result bitmap. */
internal object PdfPreviewPage {
    data class Result(val bitmap:Bitmap,val index:Int,val count:Int)
    fun read(file:File,index:Int):Result {
        val fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer=try{PdfRenderer(fd)}catch(e:Throwable){fd.close();throw e}
        renderer.use{
            require(index in 0 until renderer.pageCount)
            renderer.openPage(index).use{page->
                require(page.width>0 && page.height>0)
                val scale=minOf(2f,1600f/maxOf(page.width,page.height))
                val bitmap=Bitmap.createBitmap((page.width*scale).toInt().coerceAtLeast(1),(page.height*scale).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
                try{
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return Result(bitmap,index,renderer.pageCount)
                }catch(e:Throwable){bitmap.recycle();throw e}
            }
        }
    }
}
