package fi.vladi.tarkastussite

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import java.time.LocalDate

internal class SafetyTrendView(context:Context,private val points:List<SafetyRules.HistoryPoint>):View(context) {
    private val density=resources.displayMetrics.density
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{textSize=11*density;strokeWidth=2*density}
    init {contentDescription=points.joinToString("; "){it.round.date+" "+(it.score.percent?.toPlainString()?.plus("%") ?: "—")}}
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas);canvas.drawColor(Color.WHITE)
        val left=42*density;val right=width-16*density;val top=16*density;val bottom=height-36*density
        if(right<=left || bottom<=top || points.isEmpty()) return
        for(i in 0..4) {
            val y=bottom-(bottom-top)*i/4
            paint.color=Color.rgb(220,230,226);canvas.drawLine(left,y,right,y,paint)
            paint.color=Color.DKGRAY;canvas.drawText((i*25).toString()+"%",3*density,y,paint)
        }
        val first=LocalDate.parse(points.first().round.date).toEpochDay()
        val last=LocalDate.parse(points.last().round.date).toEpochDay()
        val span=(last-first).coerceAtLeast(1)
        var previous:Pair<Float,Float>?=null
        for(point in points) {
            val percent=point.score.percent?.toFloat()
            if(percent==null) {previous=null;continue}
            val x=if(last==first)(left+right)/2 else left+(right-left)*(LocalDate.parse(point.round.date).toEpochDay()-first).toFloat()/span.toFloat()
            val y=bottom-(bottom-top)*percent/100
            paint.color=Color.rgb(35,101,93)
            previous?.let{canvas.drawLine(it.first,it.second,x,y,paint)}
            canvas.drawCircle(x,y,4*density,paint);previous=x to y
        }
        paint.color=Color.DKGRAY
        canvas.drawText(points.first().round.date,left,height-10*density,paint)
        if(last!=first) {
            val s=points.last().round.date
            if(right-left>paint.measureText(s)*2+8*density) canvas.drawText(s,right-paint.measureText(s),height-10*density,paint)
        }
    }
}
