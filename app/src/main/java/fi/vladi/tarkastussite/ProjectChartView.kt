package fi.vladi.tarkastussite

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/** Small native chart: data stays in memory; exact values remain available to TalkBack. */
internal class ProjectChartView(context:Context,private val points:List<Point>,private val accent:Int,private val donut:Boolean):View(context) {
    data class Point(val label:String,val value:Double,val display:String,val color:Int)
    private val d=resources.displayMetrics.density
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    init {
        contentDescription=points.joinToString("; "){it.label+": "+it.display}
        importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        if(width<=0 || height<=0 || points.isEmpty())return
        if(donut){
            val total=points.sumOf{it.value}
            if(total<=0.0 || !total.isFinite())return
            val radius=(minOf(width.toFloat(),height.toFloat())-38*d)/2
            if(radius<=0)return
            val cx=width/2f;val cy=height/2f
            val oval=RectF(cx-radius,cy-radius,cx+radius,cy+radius)
            p.style=Paint.Style.STROKE;p.strokeWidth=25*d;p.strokeCap=Paint.Cap.BUTT
            var start=-90f
            for(point in points){
                val sweep=(point.value/total*360).toFloat()
                p.color=point.color;canvas.drawArc(oval,start,sweep,false,p);start+=sweep
            }
            p.style=Paint.Style.FILL
            return
        }
        val max=points.maxOf{it.value}
        if(max<=0.0 || !max.isFinite())return
        val left=8*d;val right=width-8*d;val top=16*d;val bottom=height-25*d
        if(right<=left || bottom<=top)return
        p.style=Paint.Style.FILL;p.strokeWidth=d
        for(i in 0..4){
            val y=bottom-(bottom-top)*i/4
            p.color=Color.rgb(225,234,230);canvas.drawLine(left,y,right,y,p)
        }
        val step=(right-left)/points.size
        for((i,point) in points.withIndex()){
            val center=left+step*(i+.5f)
            val h=((bottom-top)*point.value/max).toFloat().coerceIn(0f,bottom-top)
            p.color=accent
            if(h>0f)canvas.drawRoundRect(RectF(center-step*.29f,bottom-h,center+step*.29f,bottom),3*d,3*d,p)
            p.color=Color.rgb(28,48,44);p.textAlign=Paint.Align.CENTER;p.textSize=10*d
            if(step>=p.measureText(point.label)+2*d)canvas.drawText(point.label,center,height-7*d,p)
            val maxTextWidth=step-3*d
            if(maxTextWidth>0 && p.measureText(point.display)<=maxTextWidth && h>0f){
                canvas.drawText(point.display,center,(bottom-h-4*d).coerceAtLeast(11*d),p)
            }
        }
        p.textAlign=Paint.Align.LEFT
    }
}
