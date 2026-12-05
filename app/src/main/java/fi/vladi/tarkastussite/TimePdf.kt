package fi.vladi.tarkastussite

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File

internal object TimePdf {
    fun write(file:File,report:TimeReport,profile:PdfProfile=PdfProfile()) {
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
            y=profile.start(page!!.canvas,number)
        }
        fun text(value:String) {
            budget.text(value)
            val layout=StaticLayout.Builder.obtain(value,0,value.length,paint,523).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
            var line=0
            while(line<layout.lineCount) {
                if(page==null) start()
                val top=layout.getLineTop(line)
                var end=line
                while(end<layout.lineCount && y+layout.getLineBottom(end)-top<=profile.bodyBottom) end++
                if(end==line) { start(); continue }
                val height=(layout.getLineBottom(end-1)-top).toFloat()
                val canvas=page!!.canvas
                canvas.save(); canvas.clipRect(36f,y,559f,y+height); canvas.translate(36f,y-top); layout.draw(canvas); canvas.restore()
                y+=height+5; line=end
                if(line<layout.lineCount) start()
            }
        }
        try {
            text(report.title); text(report.period)
            text(report.totalLabel+": "+WorkTime.formatDuration(report.totalMinutes))
            for(row in report.rows) {
                if(y>profile.bodyBottom-85) start()
                val values=listOf(row.date,row.worker,row.employer,row.project,row.start,row.end,row.pause.toString(),WorkTime.formatDuration(row.minutes.toLong()),row.notes)
                text(report.headings.zip(values).filter { it.second.isNotBlank() }.joinToString("\n") { (k,v)->"$k: $v" })
                y+=8
            }
            page?.let { profile.sign(it.canvas) }
            finish()
            file.outputStream().use { document.writeTo(it); it.fd.sync() }
        } catch(e:Throwable){file.delete();throw e} finally { try{finish()}finally{document.close()} }
    }
}
