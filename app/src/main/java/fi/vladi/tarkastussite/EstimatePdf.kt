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
    fun write(file:File,blocks:List<String>) {
        require(blocks.isNotEmpty())
        val document=PdfDocument()
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize=12f; color=Color.rgb(24,43,39) }
        val header=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=16f; color=Color.rgb(35,101,93); typeface=Typeface.DEFAULT_BOLD }
        var page:PdfDocument.Page?=null
        var number=0
        var y=0f
        fun finish() { page?.let { document.finishPage(it) }; page=null }
        fun start() {
            finish(); number++
            page=document.startPage(PdfDocument.PageInfo.Builder(595,842,number).create())
            page!!.canvas.drawText("Tarkastus Site",36f,36f,header)
            page!!.canvas.drawText(number.toString(),535f,810f,paint)
            y=56f
        }
        try {
            for(value in blocks) {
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
            finish()
            file.outputStream().use { document.writeTo(it); it.fd.sync() }
        } finally { finish(); document.close() }
    }
}
