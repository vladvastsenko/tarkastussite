package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfPreviewZoomAndroidTest {
    @Test fun pinchingAndDraggingChangePreviewUntilANewPageIsBound(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync {
            val view=ZoomablePdfPageView(inst.targetContext)
            view.layout(0,0,400,400)
            val page=Bitmap.createBitmap(400,400,Bitmap.Config.ARGB_8888)
            val frame=Bitmap.createBitmap(400,400,Bitmap.Config.ARGB_8888)
            try{
                page.eraseColor(Color.WHITE)
                Canvas(page).drawRect(196f,0f,204f,400f,Paint().apply{color=Color.RED})
                view.bind(page)
                fun draw() { frame.eraseColor(Color.BLACK); view.draw(Canvas(frame)) }
                draw()
                assertEquals(Color.RED,frame.getPixel(200,200))

                val down=SystemClock.uptimeMillis()
                var now=down
                fun touch(action:Int,vararg xs:Float) {
                    val properties=Array(xs.size){index->MotionEvent.PointerProperties().apply{id=index;toolType=MotionEvent.TOOL_TYPE_FINGER}}
                    val points=Array(xs.size){index->MotionEvent.PointerCoords().apply{x=xs[index];y=200f;pressure=1f;size=0.1f}}
                    val event=MotionEvent.obtain(down,now,action,xs.size,properties,points,0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0)
                    try{assertTrue(view.onTouchEvent(event))}finally{event.recycle()}
                    now+=20
                }
                touch(MotionEvent.ACTION_DOWN,140f)
                touch(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),140f,260f)
                touch(MotionEvent.ACTION_MOVE,100f,300f)
                touch(MotionEvent.ACTION_MOVE,40f,360f)
                touch(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),40f,360f)
                touch(MotionEvent.ACTION_MOVE,90f)
                touch(MotionEvent.ACTION_UP,90f)
                draw()
                assertEquals(Color.WHITE,frame.getPixel(200,200))
                assertEquals(Color.RED,frame.getPixel(250,200))
                assertTrue(view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,null))

                view.bind(page)
                draw()
                assertEquals(Color.RED,frame.getPixel(200,200))
                assertFalse(view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,null))
                view.bind(null)
                draw()
                assertEquals(Color.BLACK,frame.getPixel(200,200))
            }finally{
                view.bind(null);page.recycle();frame.recycle()
            }
        }
    }
}
