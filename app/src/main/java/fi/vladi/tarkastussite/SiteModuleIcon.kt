package fi.vladi.tarkastussite

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** Small consistent native line icons; the adjacent localized module name supplies meaning. */
internal class SiteModuleIcon(context:Context,private val module:Int,color:Int):View(context) {
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply{this.color=color;style=Paint.Style.STROKE;strokeWidth=1.65f;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
    init {importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas);canvas.save();canvas.scale(width/24f,height/24f)
        fun line(vararg xy:Float){val path=Path();path.moveTo(xy[0],xy[1]);for(i in 2 until xy.size step 2)path.lineTo(xy[i],xy[i+1]);canvas.drawPath(path,pen)}
        fun rect(l:Float,t:Float,r:Float,b:Float){canvas.drawRoundRect(RectF(l,t,r,b),1.5f,1.5f,pen)}
        fun circle(x:Float,y:Float,r:Float)=canvas.drawCircle(x,y,r,pen)
        fun check(x:Float,y:Float){line(x,y,x+2,y+2,x+6,y-2)}
        fun document(){line(5f,3f,15f,3f,19f,7f,19f,21f,5f,21f,5f,3f);line(15f,3f,15f,7f,19f,7f)}
        when(module){
            0->{circle(9f,7f,3f);canvas.drawArc(RectF(3f,12f,15f,23f),180f,180f,false,pen);circle(18f,9f,2.4f);canvas.drawArc(RectF(15f,13f,23f,22f),180f,180f,false,pen)}
            1->{rect(5f,3f,19f,21f);for(x in listOf(8f,15f))for(y in listOf(7f,11f,15f))line(x,y,x+1,y);line(11f,21f,11f,18f,13f,18f,13f,21f)}
            2->{rect(4f,3f,20f,21f);line(8f,3f,8f,21f);line(11f,8f,17f,8f);line(11f,12f,17f,12f);line(11f,16f,15f,16f)}
            4->{circle(12f,12f,9f);line(12f,6f,12f,12f,16f,14f)}
            5->{rect(3f,5f,21f,21f);line(7f,3f,7f,7f);line(17f,3f,17f,7f);line(3f,9f,21f,9f);line(6f,12f,13f,12f);line(10f,16f,18f,16f)}
            6->{document();line(8f,11f,16f,11f);line(8f,15f,16f,15f);line(8f,18f,12f,18f)}
            7->{document();line(9f,12f,15f,12f);line(12f,9f,12f,15f);line(9f,18f,15f,18f)}
            8->{rect(3f,4f,21f,20f);line(7f,16f,7f,12f);line(12f,16f,12f,8f);line(17f,16f,17f,10f)}
            9,12->{line(12f,3f,20f,6f,19f,15f,16f,19f,12f,22f,8f,19f,5f,15f,4f,6f,12f,3f);check(9f,12f)}
            10->{line(3f,7f,12f,3f,21f,7f,21f,17f,12f,21f,3f,17f,3f,7f,12f,11f,21f,7f);line(12f,11f,12f,21f)}
            16->{rect(3f,4f,21f,21f);line(3f,10f,21f,10f);line(3f,16f,21f,16f);line(9f,4f,9f,21f);line(15f,4f,15f,21f)}
            SiteNavigation.DEFECTS->{line(12f,3f,22f,20f,2f,20f,12f,3f);line(12f,9f,12f,13f);circle(12f,16.5f,.5f)}
            15->{rect(4f,3f,20f,21f);check(6f,8f);line(13f,8f,17f,8f);check(6f,15f);line(13f,15f,17f,15f)}
            11->{document();check(9f,13f);line(8f,18f,16f,18f)}
            13->{line(3f,7f,3f,20f,21f,20f,21f,8f,12f,8f,10f,5f,3f,5f,3f,7f);line(7f,12f,17f,12f);line(7f,16f,15f,16f)}
            3->{circle(12f,12f,3f);circle(12f,12f,8f);for(i in 0..7){val a=i*Math.PI/4;line((12+8*kotlin.math.cos(a)).toFloat(),(12+8*kotlin.math.sin(a)).toFloat(),(12+10*kotlin.math.cos(a)).toFloat(),(12+10*kotlin.math.sin(a)).toFloat())}}
            else->{line(3f,11f,12f,3f,21f,11f);line(6f,10f,6f,21f,18f,21f,18f,10f);line(10f,21f,10f,15f,14f,15f,14f,21f)}
        }
        canvas.restore()
    }
}
