package fi.vladi.tarkastussite

import android.graphics.*
import fi.vladi.tarkastussite.data.SiteDao
import java.io.ByteArrayOutputStream
import kotlin.math.*

internal object PhotoMarkupRenderer {
    fun original(dao:SiteDao,kind:String,id:String):ByteArray=requireNotNull(when(kind){
        "diary"->dao.photoBytes(id)
        "receipt"->dao.receiptBytes(id)
        "safety"->dao.safetyPhotoBytes(id)
        "warranty"->dao.warrantyPhotoBytes(id)
        "handover"->dao.handoverPhotoBytes(id)
        else->null
    })
    fun draw(canvas:Canvas,rows:List<PhotoMarks.Mark>,w:Float,h:Float) {
        val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
        canvas.save();canvas.clipRect(0f,0f,w,h)
        for(m in rows){
            if(!PhotoMarks.valid(m))continue
            val p=m.points.first();val q=m.points.last()
            val x=p.x*w;val y=p.y*h;val a=q.x*w;val b=q.y*h
            val size=min(w,h);pen.color=m.color;pen.strokeWidth=m.width*size;pen.style=Paint.Style.STROKE
            when(m.tool){
                "free"->{val path=Path();path.moveTo(x,y);m.points.drop(1).forEach{path.lineTo(it.x*w,it.y*h)};canvas.drawPath(path,pen)}
                "line"->canvas.drawLine(x,y,a,b,pen)
                "arrow"->{
                    canvas.drawLine(x,y,a,b,pen)
                    val angle=atan2(b-y,a-x);val len=min(hypot(a-x,b-y)*0.45f,max(pen.strokeWidth*4,0.035f*size))
                    for(delta in listOf(-0.55f,0.55f))canvas.drawLine(a,b,a-len*cos(angle+delta),b-len*sin(angle+delta),pen)
                }
                "rect"->canvas.drawRect(min(x,a),min(y,b),max(x,a),max(y,b),pen)
                "oval"->canvas.drawOval(min(x,a),min(y,b),max(x,a),max(y,b),pen)
                "text"->{
                    pen.style=Paint.Style.FILL;pen.textSize=max(size*0.025f,pen.strokeWidth*4);pen.typeface=Typeface.DEFAULT_BOLD
                    val baseline=(y-pen.ascent()).coerceAtMost(h-pen.descent())
                    // Thin contrast outline preserves legibility.
                    val color=pen.color;pen.style=Paint.Style.STROKE;pen.color=if(color==Color.BLACK)Color.WHITE else Color.BLACK;pen.strokeWidth=max(1f,pen.textSize*0.08f)
                    canvas.drawText(m.text,x,baseline,pen)
                    pen.style=Paint.Style.FILL;pen.color=color;canvas.drawText(m.text,x,baseline,pen)
                }
            }
        }
        canvas.restore()
    }
    fun hasMarks(dao:SiteDao,kind:String,id:String):Boolean =
        dao.photoMarkup(kind,id)?.let{PhotoMarks.decode(it.marks).isNotEmpty()} ?: false

    /** Caller owns the decoded image and must recycle it after the PDF page is finished. */
    fun renderBitmap(dao:SiteDao,kind:String,id:String):Bitmap {
        val bytes=original(dao,kind,id)
        val rows=dao.photoMarkup(kind,id)?.let{PhotoMarks.decode(it.marks)}.orEmpty()
        val image=StoredPhoto.decode(bytes,rows.isNotEmpty())
        try {
            if(rows.isNotEmpty())draw(Canvas(image),rows,image.width.toFloat(),image.height.toFloat())
            return image
        } catch(e:Throwable){image.recycle();throw e}
    }
    fun renderBytes(dao:SiteDao,kind:String,id:String):ByteArray {
        val bytes=original(dao,kind,id)
        if(dao.photoMarkup(kind,id)?.let{PhotoMarks.decode(it.marks)}.orEmpty().isEmpty())return bytes
        val image=renderBitmap(dao,kind,id)
        return try{
            ByteArrayOutputStream().use{out->check(image.compress(Bitmap.CompressFormat.JPEG,92,out));out.toByteArray()}
        }finally{image.recycle()}
    }
}
