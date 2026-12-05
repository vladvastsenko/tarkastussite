package fi.vladi.tarkastussite

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

internal class PhotoMarkupView(context:Context,private val image:Bitmap,initial:List<PhotoMarks.Mark>):View(context){
    private val history=PhotoMarks.History(initial)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    var tool="free"
    var color=PhotoMarks.colors.first()
    var lineWidth=0.008f
    var caption=""
    private var zoom=1f
    private var dx=0f
    private var dy=0f
    private var lastX=0f
    private var lastY=0f
    private var draft=mutableListOf<PhotoMarks.Point>()
    var onRejected:()->Unit={}
    private fun scale()=min(width.toFloat()/image.width,height.toFloat()/image.height)*zoom
    private fun left()=(width-image.width*scale())/2+dx
    private fun top()=(height-image.height*scale())/2+dy
    private fun clampPan(){
        val x=max(0f,(image.width*scale()-width)/2);val y=max(0f,(image.height*scale()-height)/2)
        dx=dx.coerceIn(-x,x);dy=dy.coerceIn(-y,y)
    }
    fun setZoom(value:Float){zoom=value.coerceIn(1f,4f);clampPan();invalidate()}
    fun values()=history.values()
    fun undo(){draft.clear();history.undo();invalidate()}
    fun redo(){draft.clear();history.redo();invalidate()}
    private fun point(x:Float,y:Float)=PhotoMarks.Point(((x-left())/(image.width*scale())).coerceIn(0f,1f),((y-top())/(image.height*scale())).coerceIn(0f,1f))
    private fun pending():PhotoMarks.Mark? {
        if(draft.isEmpty() || tool=="pan")return null
        return PhotoMarks.Mark(tool,color,lineWidth,if(tool=="free")draft.toList() else if(tool=="text")listOf(draft.first()) else listOf(draft.first(),draft.last()),if(tool=="text")caption.trim() else "")
    }
    override fun onDraw(canvas:Canvas){
        canvas.drawColor(Color.rgb(38,44,43));canvas.save()
        canvas.translate(left(),top());canvas.scale(scale(),scale())
        canvas.drawBitmap(image,0f,0f,paint)
        PhotoMarkupRenderer.draw(canvas,history.values()+listOfNotNull(pending()),image.width.toFloat(),image.height.toFloat())
        canvas.restore()
    }
    override fun onTouchEvent(event:MotionEvent):Boolean{
        if(width==0 || height==0)return false
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{
                parent?.requestDisallowInterceptTouchEvent(true)
                lastX=event.x;lastY=event.y;draft.clear()
                if(tool!="pan" && event.x in left()..(left()+image.width*scale()) && event.y in top()..(top()+image.height*scale()))draft.add(point(event.x,event.y))
                invalidate();return true
            }
            MotionEvent.ACTION_MOVE->{
                if(tool=="pan"){dx+=event.x-lastX;dy+=event.y-lastY;clampPan()}
                else if(draft.isNotEmpty() && tool!="text"){
                    val p=point(event.x,event.y)
                    if(tool=="free"){if(draft.size<512 && p!=draft.last())draft.add(p)}
                    else if(draft.size==1)draft.add(p) else draft[1]=p
                }
                lastX=event.x;lastY=event.y;invalidate();return true
            }
            MotionEvent.ACTION_POINTER_DOWN->{draft.clear();invalidate();return true}
            MotionEvent.ACTION_UP->{
                if(tool!="pan" && draft.isNotEmpty()){
                    if(tool!="text"){
                        val p=point(event.x,event.y)
                        if(tool=="free"){if(draft.size<512 && p!=draft.last())draft.add(p)}
                        else if(draft.size==1)draft.add(p)else draft[1]=p
                    }
                    val m=pending()
                    if(m!=null && !history.add(m))onRejected()
                }
                draft.clear();parent?.requestDisallowInterceptTouchEvent(false);invalidate();performClick();return true
            }
            MotionEvent.ACTION_CANCEL->{draft.clear();parent?.requestDisallowInterceptTouchEvent(false);invalidate();return true}
        }
        return true
    }
    override fun performClick():Boolean{super.performClick();return true}
}
