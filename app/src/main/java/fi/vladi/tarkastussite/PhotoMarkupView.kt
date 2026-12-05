package fi.vladi.tarkastussite

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.ScaleGestureDetector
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
    private var multi=false
    private var draft=mutableListOf<PhotoMarks.Point>()
    private var selected=-1
    private var moveStart:PhotoMarks.Point?=null
    private var movePreview:PhotoMarks.Mark?=null
    var onRejected:()->Unit={}
    var onSelection:(PhotoMarks.Mark?)->Unit={}
    var onZoom:(Float)->Unit={}
    private fun scale()=min(width.toFloat()/image.width,height.toFloat()/image.height)*zoom
    private fun left()=(width-image.width*scale())/2+dx
    private fun top()=(height-image.height*scale())/2+dy
    private fun clampPan(){
        val x=max(0f,(image.width*scale()-width)/2);val y=max(0f,(image.height*scale()-height)/2)
        dx=dx.coerceIn(-x,x);dy=dy.coerceIn(-y,y)
    }
    private fun zoomAt(value:Float,x:Float,y:Float){
        val old=scale();if(old<=0f)return
        val ix=(x-left())/old;val iy=(y-top())/old
        zoom=value.coerceIn(1f,4f)
        dx=x-ix*scale()-(width-image.width*scale())/2
        dy=y-iy*scale()-(height-image.height*scale())/2
        clampPan();invalidate()
    }
    private val detector=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
        private var fx=0f;private var fy=0f
        override fun onScaleBegin(d:ScaleGestureDetector):Boolean{fx=d.focusX;fy=d.focusY;return true}
        override fun onScale(d:ScaleGestureDetector):Boolean{
            dx+=d.focusX-fx;dy+=d.focusY-fy;fx=d.focusX;fy=d.focusY
            zoomAt(zoom*d.scaleFactor,fx,fy);onZoom(zoom);return true
        }
    }).apply{isQuickScaleEnabled=false}
    fun setZoom(value:Float){if(width>0 && height>0)zoomAt(value,width/2f,height/2f)else zoom=value.coerceIn(1f,4f)}
    fun values()=history.values()
    fun selectedMark()=history.values().getOrNull(selected)
    fun select(index:Int){selected=if(index in history.values().indices)index else -1;movePreview=null;moveStart=null;onSelection(selectedMark());invalidate()}
    fun deleteSelected(){if(history.remove(selected))select(-1)else onRejected()}
    fun updateSelected(newColor:Int,newWidth:Float,newText:String){
        val m=selectedMark() ?: return
        if(history.replace(selected,m.copy(color=newColor,width=newWidth,text=if(m.tool=="text")newText.trim() else ""))) {onSelection(selectedMark());invalidate()}else onRejected()
    }
    fun undo(){draft.clear();history.undo();select(-1)}
    fun redo(){draft.clear();history.redo();select(-1)}
    private fun point(x:Float,y:Float)=PhotoMarks.Point(((x-left())/(image.width*scale())).coerceIn(0f,1f),((y-top())/(image.height*scale())).coerceIn(0f,1f))
    private fun pending():PhotoMarks.Mark? {
        if(draft.isEmpty() || tool=="pan" || tool=="select")return null
        return PhotoMarks.Mark(tool,color,lineWidth,if(tool=="free")draft.toList() else if(tool=="text")listOf(draft.first()) else listOf(draft.first(),draft.last()),if(tool=="text")caption.trim() else "")
    }
    private fun bounds(m:PhotoMarks.Mark):RectF{
        val w=image.width.toFloat();val h=image.height.toFloat()
        val r=RectF(m.points.minOf{it.x}*w,m.points.minOf{it.y}*h,m.points.maxOf{it.x}*w,m.points.maxOf{it.y}*h)
        if(m.tool=="text"){
            val p=Paint().apply{textSize=max(min(w,h)*0.025f,m.width*min(w,h)*4);typeface=Typeface.DEFAULT_BOLD}
            r.right=(r.left+p.measureText(m.text)).coerceAtMost(w);r.bottom=(r.top+p.textSize*1.35f).coerceAtMost(h)
        }
        val pad=12f*resources.displayMetrics.density/scale();r.inset(-pad,-pad);return r
    }
    private fun hit(x:Float,y:Float):Int{
        val a=(x-left())/scale();val b=(y-top())/scale()
        return history.values().indices.reversed().firstOrNull{bounds(history.values()[it]).contains(a,b)} ?: -1
    }
    override fun onDraw(canvas:Canvas){
        canvas.drawColor(Color.rgb(38,44,43));canvas.save()
        canvas.translate(left(),top());canvas.scale(scale(),scale())
        canvas.drawBitmap(image,0f,0f,paint)
        val rows=history.values().mapIndexed{i,m->if(i==selected)movePreview ?: m else m}
        PhotoMarkupRenderer.draw(canvas,rows+listOfNotNull(pending()),image.width.toFloat(),image.height.toFloat())
        rows.getOrNull(selected)?.let{m->
            val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.CYAN;style=Paint.Style.STROKE;strokeWidth=2f/scale();pathEffect=DashPathEffect(floatArrayOf(8f/scale(),5f/scale()),0f)}
            canvas.drawRect(bounds(m),p)
        }
        canvas.restore()
    }
    override fun onTouchEvent(event:MotionEvent):Boolean{
        if(width==0 || height==0)return false
        if(event.actionMasked==MotionEvent.ACTION_DOWN)multi=false
        if(event.pointerCount>1 || event.actionMasked==MotionEvent.ACTION_POINTER_DOWN){multi=true;draft.clear();moveStart=null;movePreview=null}
        detector.onTouchEvent(event)
        if(multi){
            parent?.requestDisallowInterceptTouchEvent(true)
            if(event.actionMasked in listOf(MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL)){multi=false;parent?.requestDisallowInterceptTouchEvent(false)}
            invalidate();return true
        }
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{
                parent?.requestDisallowInterceptTouchEvent(true)
                lastX=event.x;lastY=event.y;draft.clear()
                if(tool=="select"){
                    val index=hit(event.x,event.y);select(index)
                    if(index>=0)moveStart=point(event.x,event.y)
                }else if(tool!="pan" && event.x in left()..(left()+image.width*scale()) && event.y in top()..(top()+image.height*scale())){select(-1);draft.add(point(event.x,event.y))}
                invalidate();return true
            }
            MotionEvent.ACTION_MOVE->{
                if(tool=="pan"){dx+=event.x-lastX;dy+=event.y-lastY;clampPan()}
                else if(tool=="select"){
                    val start=moveStart;val mark=selectedMark()
                    if(start!=null && mark!=null){val p=point(event.x,event.y);movePreview=PhotoMarks.moved(mark,p.x-start.x,p.y-start.y)}
                }else if(draft.isNotEmpty() && tool!="text"){
                    val p=point(event.x,event.y)
                    if(tool=="free"){if(draft.size<512 && p!=draft.last())draft.add(p)}
                    else if(draft.size==1)draft.add(p) else draft[1]=p
                }
                lastX=event.x;lastY=event.y;invalidate();return true
            }
            MotionEvent.ACTION_UP->{
                if(tool=="select"){movePreview?.let{if(!history.replace(selected,it))onRejected()};moveStart=null;movePreview=null;onSelection(selectedMark())}
                else if(tool!="pan" && draft.isNotEmpty()){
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
            MotionEvent.ACTION_CANCEL->{draft.clear();moveStart=null;movePreview=null;parent?.requestDisallowInterceptTouchEvent(false);invalidate();return true}
        }
        return true
    }
    override fun performClick():Boolean{super.performClick();return true}
}
