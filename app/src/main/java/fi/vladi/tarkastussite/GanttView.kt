package fi.vladi.tarkastussite

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextUtils
import android.text.TextPaint
import android.view.View
import fi.vladi.tarkastussite.data.SiteTask
import fi.vladi.tarkastussite.data.TaskDependency
import java.time.LocalDate

internal object GanttScale {
    fun span(start:LocalDate,end:LocalDate):Long=(end.toEpochDay()-start.toEpochDay()+1).coerceAtLeast(1)
    fun offset(start:LocalDate,date:LocalDate):Long=date.toEpochDay()-start.toEpochDay()
}
internal class GanttView(context:Context,private val tasks:List<SiteTask>,private val all:List<SiteTask>,
    private val edges:List<TaskDependency>,language:String):View(context) {
    private val first=tasks.minOf { LocalDate.parse(it.startDate) }
    private val last=tasks.maxOf { LocalDate.parse(it.endDate) }
    private val days=GanttScale.span(first,last)
    private val density=resources.displayMetrics.density
    private val titleWidth=180f*density
    private val rowHeight=64f*density
    private val header=56f*density
    private val chartWidth=(days.coerceAtMost(240)*24f*density).coerceAtLeast(360f*density)
    private val dayWidth=chartWidth/days
    private val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize=12f*density }
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG)
    init {
        contentDescription=Labels.text(language,82)+": "+tasks.joinToString("; "){it.title+" "+it.startDate+" – "+it.endDate+" "+it.progress+"%"}
    }
    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int) {
        setMeasuredDimension((titleWidth+chartWidth+20*density).toInt(),(header+rowHeight*tasks.size+16*density).toInt())
    }
    override fun onDraw(canvas:Canvas) {
        canvas.drawColor(Color.WHITE)
        paint.color=Color.DKGRAY
        val tick=maxOf(1L,(days+11)/12)
        var day=0L
        while(day<days) {
            val x=titleWidth+day*dayWidth
            fill.color=Color.rgb(224,231,228); canvas.drawLine(x,header,x,height.toFloat(),fill)
            val date=first.plusDays(day)
            canvas.drawText(date.toString(),x+2*density,22*density,paint)
            day+=tick
        }
        canvas.drawText(last.toString(),titleWidth+chartWidth-80*density,42*density,paint)
        val today=LocalDate.now()
        tasks.forEachIndexed { index,task ->
            val y=header+index*rowHeight
            val left=titleWidth+GanttScale.offset(first,LocalDate.parse(task.startDate))*dayWidth
            val right=titleWidth+(GanttScale.offset(first,LocalDate.parse(task.endDate))+1)*dayWidth
            paint.color=Color.DKGRAY
            val name=TextUtils.ellipsize(task.title,paint,titleWidth-12*density,TextUtils.TruncateAt.END)
            canvas.drawText(name.toString(),4*density,y+19*density,paint)
            canvas.drawText(task.startDate+" – "+task.endDate,4*density,y+40*density,paint)
            fill.color=if(TaskRules.scheduleConflict(task,all,edges) || TaskRules.overdue(task,today)) Color.rgb(176,73,53) else Color.rgb(145,180,172)
            val bar=RectF(left,y+12*density,right.coerceAtLeast(left+2*density),y+36*density)
            canvas.drawRect(bar,fill)
            if(task.progress>0) {
                fill.color=Color.rgb(35,101,93)
                canvas.drawRect(bar.left,bar.top,bar.left+bar.width()*task.progress/100f,bar.bottom,fill)
            }
            paint.color=Color.DKGRAY
            canvas.drawText(task.progress.toString()+"%",left,y+51*density,paint)
        }
    }
}
