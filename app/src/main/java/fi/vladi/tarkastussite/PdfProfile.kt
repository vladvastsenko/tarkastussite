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
    val logo:String="", val signature:String="", val language:String="en", val logoLeft:Boolean=false,
    val phone:String="", val email:String="", val photoQuality:PdfPhotoQuality=PdfPhotoQuality.ORDINARY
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
            return PdfProfile(fullName,value("position"),value("header"),value("footer"),value("logo"),value("signature"),language,prefs.getString(PREFIX+"logo_side","right")=="left",
                value("phone",prefs.getString("profile_phone","").orEmpty()),value("email",prefs.getString("profile_email","").orEmpty()),PdfPhotoQuality.read(prefs.getString(PdfPhotoQuality.PREFERENCE,null)))
        }
    }
    private val logoBitmap by lazy { decode(logo) }
    private val signatureBitmap by lazy { decode(signature) }
    val bodyBottom:Float get()=if(signature.isNotBlank()) 700f else 779f
    private fun decode(value:String):Bitmap? {
        if(value.isBlank())return null
        val bytes=Base64.decode(value,Base64.DEFAULT)
        return requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
    }
    private fun layout(canvas:Canvas?,value:String,x:Float,y:Float,width:Int,size:Float,maxLines:Int):Float {
        if(value.isBlank())return y
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.DKGRAY;textSize=size}
        val layout=StaticLayout.Builder.obtain(value,0,value.length,paint,width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END).build()
        canvas?.let{it.save();it.translate(x,y);layout.draw(it);it.restore()}
        return y+layout.height+3f
    }
    private fun image(canvas:Canvas,bitmap:Bitmap,x:Float,y:Float,width:Float,height:Float,right:Boolean=false){
        val scale=minOf(width/bitmap.width,height/bitmap.height)
        val left=if(right)x+width-bitmap.width*scale else x
        canvas.drawBitmap(bitmap,null,RectF(left,y,left+bitmap.width*scale,y+bitmap.height*scale),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }
    fun start(canvas:Canvas?,number:Int,total:Int=number):Float {
        val hasLogo=logo.isNotBlank()
        if(canvas!=null){
            val pagePaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.DKGRAY;textSize=10f}
            val rule=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.LTGRAY;strokeWidth=0.5f}
            canvas.drawLine(36f,785f,559f,785f,rule)
            canvas.drawText("$number/$total",36f,810f,pagePaint)
            logoBitmap?.let{image(canvas,it,if(logoLeft)36f else 425f,18f,134f,52f,!logoLeft)}
        }
        var y=24f
        val detailsX=if(hasLogo && logoLeft)186f else 36f
        y=layout(canvas,listOf(name,position).filter{it.isNotBlank()}.joinToString("\n"),detailsX,y,if(hasLogo)373 else 523,11f,3)
        if(phone.isNotBlank())y=layout(canvas,ContactLabels.phone(language)+": "+phone,detailsX,y,if(hasLogo)373 else 523,10f,4)
        if(email.isNotBlank())y=layout(canvas,ContactLabels.email(language)+": "+email,detailsX,y,if(hasLogo)373 else 523,10f,10)
        if(hasLogo)y=maxOf(y,76f)
        y=layout(canvas,header,36f,y,523,10f,4)
        layout(canvas,footer,100f,792f,459,9f,3)
        return maxOf(y,36f)
    }
    fun sign(canvas:Canvas){
        signatureBitmap?.let{
            layout(canvas,Labels.text(language,334),36f,708f,523,10f,1)
            image(canvas,it,36f,723f,180f,55f)
        }
    }
}
