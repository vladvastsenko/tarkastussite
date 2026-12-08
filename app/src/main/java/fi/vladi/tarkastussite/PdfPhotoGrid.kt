package fi.vladi.tarkastussite

import android.graphics.*
import android.text.StaticLayout
import android.text.TextPaint

internal object PdfPhotoGrid {
    data class Cell(val index:Int,val x:Float,val y:Float,val width:Float,val height:Float,val caption:StaticLayout)
    private val gap=10f
    fun plan(photos:List<EstimatePdf.PhotoPage>,offset:Int,limit:Int,top:Float,bottom:Float):List<Cell>{
        val available=bottom-top
        for(n in minOf(limit,photos.size-offset) downTo 1){
            val columns=when{n<=2->1;n<=6->2;else->3}
            val rows=(n+columns-1)/columns
            val width=(523f-gap*(columns-1))/columns
            val height=(available-gap*(rows-1))/rows
            val cells=(0 until n).map{i->
                val text=photos[offset+i].caption
                val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(35,47,45);textSize=9f}
                val caption=StaticLayout.Builder.obtain(text,0,text.length,paint,width.toInt()).setIncludePad(false).build()
                Cell(offset+i,36f+(i%columns)*(width+gap),top+(i/columns)*(height+gap),width,height,caption)
            }
            if(cells.all{it.height-it.caption.height-8f>=36f})return cells
        }
        error("PDF photograph caption does not fit the available page area")
    }
    fun draw(canvas:Canvas,cell:Cell,photo:EstimatePdf.PhotoPage,quality:PdfPhotoQuality,retained:MutableList<Bitmap>){
        canvas.save();canvas.translate(cell.x,cell.y);cell.caption.draw(canvas);canvas.restore()
        val y=cell.y+cell.caption.height+5f
        val h=cell.height-cell.caption.height-8f
        val bitmap=photo.load()
        retained.add(bitmap)
        val scale=minOf(cell.width/bitmap.width,h/bitmap.height)
        val w=bitmap.width*scale
        val left=cell.x+(cell.width-w)/2
        val rendered=quality.draw(canvas,bitmap,RectF(left,y,left+w,y+bitmap.height*scale),photo.preserveDetail)
        if(rendered!==bitmap)retained.add(rendered)
    }
}
