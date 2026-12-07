package fi.vladi.tarkastussite

/** Coordinates in the view's drawable area. Zoom is relative to aspect-fit. */
internal class PdfZoomViewport {
    private var width=0f
    private var height=0f
    private var fitWidth=0f
    private var fitHeight=0f
    var zoom=1f
        private set
    var left=0f
        private set
    var top=0f
        private set
    val pageWidth get()=fitWidth*zoom
    val pageHeight get()=fitHeight*zoom
    val zoomed get()=zoom>1f
    val canZoomIn get()=zoom<4f && fitWidth>0f

    fun reset(viewWidth:Int,viewHeight:Int,imageWidth:Int,imageHeight:Int) {
        width=viewWidth.coerceAtLeast(0).toFloat()
        height=viewHeight.coerceAtLeast(0).toFloat()
        val fit=if(imageWidth>0 && imageHeight>0)minOf(width/imageWidth,height/imageHeight) else 0f
        fitWidth=imageWidth.coerceAtLeast(0)*fit
        fitHeight=imageHeight.coerceAtLeast(0)*fit
        zoom=1f
        constrain()
    }

    /** Keep the content beneath the pinch center anchored, whenever the bounds permit it. */
    fun scale(factor:Float,focusX:Float,focusY:Float) {
        if(fitWidth<=0f || !factor.isFinite() || factor<=0f || !focusX.isFinite() || !focusY.isFinite())return
        val next=(zoom*factor).coerceIn(1f,4f)
        val ratio=next/zoom
        left=focusX-(focusX-left)*ratio
        top=focusY-(focusY-top)*ratio
        zoom=next
        constrain()
    }

    fun pan(dx:Float,dy:Float) {
        if(!zoomed || !dx.isFinite() || !dy.isFinite())return
        left+=dx
        top+=dy
        constrain()
    }

    private fun constrain() {
        left=if(pageWidth<=width)(width-pageWidth)/2 else left.coerceIn(width-pageWidth,0f)
        top=if(pageHeight<=height)(height-pageHeight)/2 else top.coerceIn(height-pageHeight,0f)
    }
}
