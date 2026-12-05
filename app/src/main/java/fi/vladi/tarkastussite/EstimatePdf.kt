package fi.vladi.tarkastussite

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File

internal object EstimatePdf {
    data class PhotoPage(val caption:String,val load:()->android.graphics.Bitmap)
    fun write(file:File,blocks:List<String>,photos:List<PhotoPage> = emptyList()) {
        require(blocks.isNotEmpty())
        val budget=PdfBudget()
        val document=PdfDocument()
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize=12f; color=Color.rgb(24,43,39) }
        val header=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=16f; color=Color.rgb(35,101,93); typeface=Typeface.DEFAULT_BOLD }
        var page:PdfDocument.Page?=null
        var number=0
        var y=0f
        fun finish() { page?.let { document.finishPage(it) }; page=null }
        fun start() {
            finish(); budget.page(); number++
            page=document.startPage(PdfDocument.PageInfo.Builder(595,842,number).create())
            page!!.canvas.drawText("Tarkastus Site",36f,36f,header)
            page!!.canvas.drawText(number.toString(),535f,810f,paint)
            y=56f
        }
        try {
            for(value in blocks) {
                budget.text(value)
                if(value.isBlank()) continue
                val layout=StaticLayout.Builder.obtain(value,0,value.length,paint,523).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
                var line=0
                while(line<layout.lineCount) {
                    if(page==null) start()
                    val top=layout.getLineTop(line)
                    var end=line
                    while(end<layout.lineCount && y+layout.getLineBottom(end)-top<=785f) end++
                    if(end==line) { start(); continue }
                    val height=(layout.getLineBottom(end-1)-top).toFloat()
                    val canvas=page!!.canvas
                    canvas.save(); canvas.clipRect(36f,y,559f,y+height); canvas.translate(36f,y-top); layout.draw(canvas); canvas.restore()
                    y+=height+6; line=end
                    if(line<layout.lineCount) start()
                }
            }
            for(photo in photos) {
                budget.photo();start()
                val caption=photo.caption.take(500)
                val layout=StaticLayout.Builder.obtain(caption,0,caption.length,paint,523).setMaxLines(8).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
                val canvas=page!!.canvas
                canvas.save();canvas.translate(36f,y);layout.draw(canvas);canvas.restore()
                y+=layout.height+12
                val bitmap=photo.load()
                try {
                    val scale=minOf(523f/bitmap.width,(785f-y)/bitmap.height,1f)
                    canvas.drawBitmap(bitmap,null,android.graphics.RectF(36f,y,36f+bitmap.width*scale,y+bitmap.height*scale),Paint(Paint.FILTER_BITMAP_FLAG))
                    finish()
                } finally {bitmap.recycle()}
            }
            finish()
            file.outputStream().use { document.writeTo(it); it.fd.sync() }
        } catch(e:Throwable){file.delete();throw e} finally { try{finish()}finally{document.close()} }
    }
}
