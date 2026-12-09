package fi.vladi.tarkastussite

import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import fi.vladi.tarkastussite.data.*
import java.io.File

internal object DiaryPdf {
    fun write(file: File, project: Project, client: Client?, records: List<DiaryEntry>, language: String, dao: SiteDao, profile:PdfProfile=PdfProfile(),linked:Map<String,List<DiaryLinkReport.Section>> = emptyMap(),includeWorkerNames:Boolean=false) {
        require(records.isNotEmpty() && records.all { it.projectId==project.id })
        val entryIds=records.mapTo(hashSetOf()){it.id}
        val workersByEntry=dao.diaryWorkers().filter{it.diaryId in entryIds}.groupBy({it.diaryId},{it.workerId})
        val workerNames=if(includeWorkerNames)dao.workers().associate{it.id to it.name} else emptyMap()
        fun render(document:PdfDocument?,total:Int):Int {
        val budget=PdfBudget()
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(24,43,39); textSize=12f }
        val title=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(35,101,93); textSize=17f; typeface=Typeface.DEFAULT_BOLD }
        val footer=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.DKGRAY; textSize=10f }
        var pageNumber=0
        var page: PdfDocument.Page?=null
        var y=0f
        var active=false
        val pageBitmaps=mutableListOf<Bitmap>()
        fun t(key:Int)=Labels.text(language,key)
        fun finish() { page?.let { document?.finishPage(it) }; page=null; active=false; pageBitmaps.forEach { it.recycle() }; pageBitmaps.clear() }
        fun start() {
            finish(); budget.page(); pageNumber++
            page=document?.startPage(PdfDocument.PageInfo.Builder(595,842,pageNumber).create())
            active=true
            y=profile.start(page?.canvas,pageNumber,total)
        }
        fun text(value:String,heading:Boolean=false) {
            budget.text(value)
            if(value.isBlank()) return
            val style=if(heading)TextPaint(paint).apply{textSize=18f;typeface=Typeface.DEFAULT_BOLD;color=Color.rgb(35,101,93)} else paint
            val layout=StaticLayout.Builder.obtain(value,0,value.length,style,523).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
            var line=0
            while(line<layout.lineCount) {
                if(!active) start()
                val top=layout.getLineTop(line)
                var end=line
                while(end<layout.lineCount && y+layout.getLineBottom(end)-top<=profile.bottom(pageNumber)) end++
                if(end==line) { start(); continue }
                val height=(layout.getLineBottom(end-1)-top).toFloat()
                page?.canvas?.let{canvas->canvas.save(); canvas.clipRect(36f,y,559f,y+height); canvas.translate(36f,y-top); layout.draw(canvas); canvas.restore()}
                y+=height+5f; line=end
                if(line<layout.lineCount) start()
            }
        }
        try {
            val photos=dao.photos().groupBy { it.diaryId }
            val linkedDates=mutableSetOf<String>()
            for(record in records.sortedWith(compareBy<DiaryEntry> { it.date }.thenBy { it.createdAt })) {
                start()
                text(t(2)+" — "+record.date,true)
                text(t(1)+": "+project.name)
                text(listOf(project.street,project.city,project.country).filter{it.isNotBlank()}.joinToString(", "))
                client?.let { text(t(0)+": "+it.name) }
                val crew=workersByEntry[record.id].orEmpty()
                val count=record.workerCount ?: crew.size.takeIf{it>0}
                val names=crew.mapNotNull(workerNames::get).sorted().joinToString(", ")
                for((key,value) in listOf(24 to record.weather,25 to count?.toString().orEmpty(),43 to names,30 to record.responsible,26 to record.workPerformed,27 to record.deliveries,28 to record.interruptions,29 to record.safety,20 to record.notes)) {
                    if(value.isNotBlank()) text(t(key)+": "+value)
                }
                // One linked block per project/date, even if several diary entries exist.
                if(linkedDates.add(record.date)){
                    val sections=linked[record.date].orEmpty()
                    if(sections.isNotEmpty()){
                        text(DiaryLinkLabels.title(language))
                        for(section in sections){
                            text(t(section.label))
                            section.rows.forEach{row->text(row)}
                        }
                    }
                }
                val attached=photos[record.id].orEmpty().mapIndexed{i,photo->
                    EstimatePdf.PhotoPage(t(32)+" "+(i+1),PhotoMarkupRenderer.hasMarks(dao,"diary",photo.id)){
                        PhotoMarkupRenderer.renderBitmap(dao,"diary",photo.id)
                    }
                }
                var offset=0
                while(offset<attached.size){
                    start()
                    val cells=PdfPhotoGrid.plan(attached,offset,profile.photoCount,y,profile.bottom(pageNumber))
                    for(cell in cells){
                        budget.photo()
                        page?.canvas?.let{PdfPhotoGrid.draw(it,cell,attached[cell.index],profile.photoQuality,pageBitmaps)}
                    }
                    offset+=cells.size
                }
            }
            page?.let { profile.sign(it.canvas) }
            finish()
            return pageNumber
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
