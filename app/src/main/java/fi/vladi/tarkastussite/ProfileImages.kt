package fi.vladi.tarkastussite

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.util.Base64
import android.view.MotionEvent
import android.view.View
import java.io.ByteArrayOutputStream

internal object ProfileImages {
    fun encode(bitmap:Bitmap):String {
        val output=ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.PNG,100,output))
        require(output.size()<=3*1024*1024)
        return Base64.encodeToString(output.toByteArray(),Base64.NO_WRAP)
    }
    fun read(context:Context,uri:Uri):String {
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        requireNotNull(context.contentResolver.openInputStream(uri)).use{BitmapFactory.decodeStream(it,null,bounds)}
        require(bounds.outWidth>0 && bounds.outHeight>0)
        var sample=1
        while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1024)sample*=2
        val bitmap=requireNotNull(requireNotNull(context.contentResolver.openInputStream(uri)).use{
            BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})
        })
        try{return encode(bitmap)}finally{bitmap.recycle()}
    }
    fun preview(encoded:String):Bitmap?=runCatching{
        if(encoded.isBlank())null else Base64.decode(encoded,Base64.DEFAULT).let{BitmapFactory.decodeByteArray(it,0,it.size)}
    }.getOrNull()
}

internal class ProfileSignatureView(context:Context):View(context){
    private val ink=Path()
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.BLACK;style=Paint.Style.STROKE;strokeWidth=3f*resources.displayMetrics.density
        strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND
    }
    var hasInk=false
        private set
    init{setBackgroundColor(Color.WHITE)}
    override fun onDraw(canvas:Canvas){super.onDraw(canvas);canvas.drawPath(ink,pen)}
    override fun onTouchEvent(event:MotionEvent):Boolean{
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{parent?.requestDisallowInterceptTouchEvent(true);ink.moveTo(event.x,event.y);ink.lineTo(event.x+.1f,event.y);hasInk=true}
            MotionEvent.ACTION_MOVE->{for(i in 0 until event.historySize)ink.lineTo(event.getHistoricalX(i),event.getHistoricalY(i));ink.lineTo(event.x,event.y)}
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{parent?.requestDisallowInterceptTouchEvent(false);performClick()}
            else->return true
        }
        invalidate();return true
    }
    override fun performClick():Boolean{super.performClick();return true}
    fun clear(){ink.reset();hasInk=false;invalidate()}
    fun encoded():String{
        require(hasInk && width>0 && height>0)
        val scale=minOf(768f/width,384f/height,1f)
        val bitmap=Bitmap.createBitmap(maxOf(1,(width*scale).toInt()),maxOf(1,(height*scale).toInt()),Bitmap.Config.ARGB_8888)
        try{val canvas=Canvas(bitmap);canvas.scale(scale,scale);canvas.drawPath(ink,pen);return ProfileImages.encode(bitmap)}
        finally{bitmap.recycle()}
    }
}
