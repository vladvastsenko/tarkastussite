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
            view.layout(0,0,1200,1200)
            val page=Bitmap.createBitmap(1200,1200,Bitmap.Config.ARGB_8888)
            val frame=Bitmap.createBitmap(1200,1200,Bitmap.Config.ARGB_8888)
            try{
                page.eraseColor(Color.WHITE)
                Canvas(page).drawRect(588f,0f,612f,1200f,Paint().apply{color=Color.RED})
                view.bind(page)
                fun draw() { frame.eraseColor(Color.BLACK); view.draw(Canvas(frame)) }
                draw()
                assertEquals(Color.RED,frame.getPixel(600,600))

                val down=SystemClock.uptimeMillis()
                var now=down
                fun touch(action:Int,vararg xs:Float) {
                    val properties=Array(xs.size){index->MotionEvent.PointerProperties().apply{id=index;toolType=MotionEvent.TOOL_TYPE_FINGER}}
                    val points=Array(xs.size){index->MotionEvent.PointerCoords().apply{x=xs[index];y=600f;pressure=1f;size=0.1f}}
                    val event=MotionEvent.obtain(down,now,action,xs.size,properties,points,0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0)
                    try{assertTrue(view.onTouchEvent(event))}finally{event.recycle()}
                    now+=20
                }
                // Framework pinch recognition uses a physical minimum span, so go wide
                // enough on the high-density Android 8 and 16 emulator profiles.
                touch(MotionEvent.ACTION_DOWN,420f)
                touch(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),420f,780f)
                touch(MotionEvent.ACTION_MOVE,235f,965f)
                touch(MotionEvent.ACTION_MOVE,94f,1106f)
                touch(MotionEvent.ACTION_MOVE,20f,1180f)
                touch(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),20f,1180f)
                touch(MotionEvent.ACTION_MOVE,110f)
                touch(MotionEvent.ACTION_UP,110f)
                draw()
                assertEquals(Color.WHITE,frame.getPixel(600,600))
                assertTrue((620..720).any { frame.getPixel(it,600)==Color.RED })
                assertTrue(view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,null))

                view.bind(page)
                draw()
                assertEquals(Color.RED,frame.getPixel(600,600))
                assertFalse(view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,null))
                view.bind(null)
                draw()
                assertEquals(Color.BLACK,frame.getPixel(600,600))
            }finally{
                view.bind(null);page.recycle();frame.recycle()
            }
        }
    }
}
