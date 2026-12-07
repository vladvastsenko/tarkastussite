package fi.vladi.tarkastussite

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo

/** Draws only the already rendered preview bitmap; never allocates a larger image to zoom. */
internal class ZoomablePdfPageView(context:Context):View(context) {
    private val viewport=PdfZoomViewport()
    private val destination=RectF()
    private val paint=Paint(Paint.FILTER_BITMAP_FLAG)
    private var bitmap:Bitmap?=null
    private var lastX=0f
    private var lastY=0f
    private var lastPointer=MotionEvent.INVALID_POINTER_ID
    private val pinch=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
        override fun onScale(detector:ScaleGestureDetector):Boolean{
            viewport.scale(detector.scaleFactor,detector.focusX,detector.focusY)
            invalidate()
            return true
        }
    }).apply{isQuickScaleEnabled=false;isStylusScaleEnabled=false}

    init { importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES }

    /** Ownership stays with the dialog. Drop its reference before the dialog recycles a page. */
    fun bind(page:Bitmap?) {
        bitmap=page
        reset()
    }

    private fun reset() {
        val page=bitmap
        viewport.reset(width,height,page?.width?:0,page?.height?:0)
        lastPointer=MotionEvent.INVALID_POINTER_ID
        invalidate()
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){reset()}

    override fun onDraw(canvas:Canvas){
        val page=bitmap ?: return
        if(page.isRecycled)return
        destination.set(viewport.left,viewport.top,viewport.left+viewport.pageWidth,viewport.top+viewport.pageHeight)
        canvas.drawBitmap(page,null,destination,paint)
    }

    override fun onTouchEvent(event:MotionEvent):Boolean{
        if(bitmap==null)return false
        pinch.onTouchEvent(event)
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                if(event.pointerCount==1)remember(event,0) else lastPointer=MotionEvent.INVALID_POINTER_ID
            }
            MotionEvent.ACTION_MOVE -> if(event.pointerCount==1 && !pinch.isInProgress){
                val pointer=event.getPointerId(0)
                if(lastPointer==pointer)viewport.pan(event.x-lastX,event.y-lastY)
                remember(event,0)
                invalidate()
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val remaining=event.pointerCount-1
                if(remaining==1)remember(event,if(event.actionIndex==0)1 else 0)
                else lastPointer=MotionEvent.INVALID_POINTER_ID
            }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> {
                lastPointer=MotionEvent.INVALID_POINTER_ID
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    private fun remember(event:MotionEvent,index:Int){
        lastPointer=event.getPointerId(index)
        lastX=event.getX(index)
        lastY=event.getY(index)
    }

    override fun onInitializeAccessibilityNodeInfo(info:AccessibilityNodeInfo){
        super.onInitializeAccessibilityNodeInfo(info)
        info.isScrollable=bitmap!=null
        if(viewport.canZoomIn)info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        if(viewport.zoomed)info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action:Int,arguments:Bundle?):Boolean{
        val factor=when{
            action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD && viewport.canZoomIn -> 1.5f
            action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD && viewport.zoomed -> 1f/1.5f
            else -> return super.performAccessibilityAction(action,arguments)
        }
        viewport.scale(factor,width/2f,height/2f)
        invalidate()
        return true
    }
}
