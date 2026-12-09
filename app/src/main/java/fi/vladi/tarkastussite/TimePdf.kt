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
        fun render(document:PdfDocument?,total:Int):Int {
        val budget=PdfBudget()
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize=12f; color=Color.rgb(24,43,39) }
        val header=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=16f; color=Color.rgb(35,101,93); typeface=Typeface.DEFAULT_BOLD }
        var page:PdfDocument.Page?=null
        var number=0
        var y=0f
        var active=false
        fun finish() { page?.let { document?.finishPage(it) }; page=null; active=false }
        fun start() {
            finish(); budget.page(); number++
            page=document?.startPage(PdfDocument.PageInfo.Builder(595,842,number).create())
            active=true
            y=profile.start(page?.canvas,number,total)
        }
        fun text(value:String,heading:Boolean=false) {
            budget.text(value)
            val style=if(heading)TextPaint(paint).apply{textSize=18f;typeface=Typeface.DEFAULT_BOLD;color=Color.rgb(35,101,93)} else paint
            val layout=StaticLayout.Builder.obtain(value,0,value.length,style,523).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
            var line=0
            while(line<layout.lineCount) {
                if(!active) start()
                val top=layout.getLineTop(line)
                var end=line
                while(end<layout.lineCount && y+layout.getLineBottom(end)-top<=profile.bottom(number)) end++
                if(end==line) { start(); continue }
                val height=(layout.getLineBottom(end-1)-top).toFloat()
                page?.canvas?.let{canvas->canvas.save(); canvas.clipRect(36f,y,559f,y+height); canvas.translate(36f,y-top); layout.draw(canvas); canvas.restore()}
                y+=height+5; line=end
                if(line<layout.lineCount) start()
            }
        }
        try {
            text(report.title,true); text(report.period)
            text(report.totalLabel+": "+WorkTime.formatDuration(report.totalMinutes))
            if(report.summaries.isNotEmpty()){
                y+=6
                for(summary in report.summaries)
                    text(summary.label+": "+WorkTime.formatDuration(summary.minutes))
                y+=8
            }
            for(row in report.rows) {
                if(y>profile.bottom(number)-85) start()
                val values=listOf(row.date,row.worker,row.employer,row.project,row.start,row.end,row.pause.toString(),WorkTime.formatDuration(row.minutes.toLong()),row.notes)
                text(report.headings.zip(values).filter { it.second.isNotBlank() }.joinToString("\n") { (k,v)->"$k: $v" })
                y+=8
            }
            page?.let { profile.sign(it.canvas) }
            finish()
            return number
        } finally { finish() }
        }
        try {
            // First pass only computes page breaks; the final pass writes vector text and images.
            val total=render(null,0)
            require(total>0)
            val document=PdfDocument()
            try {
                check(render(document,total)==total){"PDF page count changed"}
                file.outputStream().use { document.writeTo(it); it.fd.sync() }
            } finally {document.close()}
        } catch(e:Throwable){file.delete();throw e}
    }
}
