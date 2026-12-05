package fi.vladi.tarkastussite

import android.content.SharedPreferences
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Base64

/** Local, opt-in snapshot; never modifies an imported PDF. */
internal data class PdfProfile(
    val name:String="", val position:String="", val header:String="", val footer:String="",
    val logo:String="", val signature:String="", val language:String="en"
) {
    companion object {
        const val PREFIX="pdf_profile_"
        val keys=listOf("name","position","signature","logo","header","footer")
        fun enabled(prefs:SharedPreferences,key:String):Boolean {
            val legacyName=key=="first_name" || key=="last_name"
            return prefs.getBoolean(PREFIX+"show_"+key,legacyName && prefs.getBoolean(PREFIX+"show_name",false))
        }
        fun select(value:String,enabled:Boolean)=if(enabled)value.trim() else ""
        fun read(prefs:SharedPreferences,language:String):PdfProfile {
            fun value(key:String,raw:String=prefs.getString(PREFIX+key,"").orEmpty())=select(raw,enabled(prefs,key))
            val fullName=listOf("first_name","last_name").map{value(it,prefs.getString("profile_"+it,"").orEmpty())}.filter{it.isNotBlank()}.joinToString(" ")
            return PdfProfile(fullName,value("position"),value("header"),value("footer"),value("logo"),value("signature"),language)
        }
    }
    private val logoBitmap by lazy { decode(logo) }
    private val signatureBitmap by lazy { decode(signature) }
    val bodyBottom:Float get()=if(signature.isNotBlank()) 700f else 785f
    private fun decode(value:String):Bitmap? {
        if(value.isBlank())return null
        val bytes=Base64.decode(value,Base64.DEFAULT)
        return requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
    }
    private fun layout(canvas:Canvas,value:String,x:Float,y:Float,width:Int,size:Float,maxLines:Int):Float {
        if(value.isBlank())return y
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.DKGRAY;textSize=size}
        val layout=StaticLayout.Builder.obtain(value,0,value.length,paint,width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END).build()
        canvas.save();canvas.translate(x,y);layout.draw(canvas);canvas.restore()
        return y+layout.height+3f
    }
    private fun image(canvas:Canvas,bitmap:Bitmap,x:Float,y:Float,width:Float,height:Float){
        val scale=minOf(width/bitmap.width,height/bitmap.height)
        canvas.drawBitmap(bitmap,null,RectF(x,y,x+bitmap.width*scale,y+bitmap.height*scale),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }
    fun start(canvas:Canvas,number:Int):Float {
        val title=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(35,101,93);textSize=16f;typeface=Typeface.DEFAULT_BOLD}
        val pagePaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.DKGRAY;textSize=10f}
        canvas.drawText("Tarkastus Site",36f,36f,title)
        canvas.drawText(number.toString(),535f,810f,pagePaint)
        logoBitmap?.let{image(canvas,it,425f,18f,134f,52f)}
        var y=56f
        y=layout(canvas,listOf(name,position).filter{it.isNotBlank()}.joinToString("\n"),36f,y,if(logoBitmap==null)523 else 380,11f,3)
        if(logoBitmap!=null)y=maxOf(y,76f)
        y=layout(canvas,header,36f,y,523,10f,4)
        layout(canvas,footer,36f,792f,485,9f,3)
        return y
    }
    fun sign(canvas:Canvas){
        signatureBitmap?.let{
            layout(canvas,Labels.text(language,334),36f,708f,523,10f,1)
            image(canvas,it,36f,723f,180f,55f)
        }
    }
}
