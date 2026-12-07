package fi.vladi.tarkastussite

import android.content.SharedPreferences
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64

/** Immutable per-export settings. All images are composited onto white for reliable PDF rendering. */
internal data class PdfProfile(
    val name:String="", val position:String="", val header:String="", val footer:String="",
    val logo:String="", val signature:String="", val language:String="en", val logoLeft:Boolean=false,
    val phone:String="", val email:String="", val photoQuality:PdfPhotoQuality=PdfPhotoQuality.ORDINARY,
    val extra:Map<String,String> = emptyMap(), val placements:Map<String,PdfLayoutOptions.Placement> = emptyMap(),
    val photoCount:Int=4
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
            val left=prefs.getString(PREFIX+"logo_side","right")=="left"
            val extra=mapOf(
                "first_name" to value("first_name",prefs.getString("profile_first_name","").orEmpty()),
                "last_name" to value("last_name",prefs.getString("profile_last_name","").orEmpty()),
                "company" to value("company"),"registration" to value("registration"),"legal_address" to value("legal_address"),
                "ui_language" to value("ui_language",Labels.names[prefs.getString("ui_language","en").orEmpty()] ?: Labels.names.getValue("en")))
            return PdfProfile(listOf(extra.getValue("first_name"),extra.getValue("last_name")).filter{it.isNotBlank()}.joinToString(" "),
                value("position"),value("header"),value("footer"),value("logo"),value("signature"),language,left,
                value("phone",prefs.getString("profile_phone","").orEmpty()),value("email",prefs.getString("profile_email","").orEmpty()),
                PdfPhotoQuality.read(prefs.getString(PdfPhotoQuality.PREFERENCE,null)),extra,
                PdfLayoutOptions.fields.associateWith{key->PdfLayoutOptions.read(key,left){k,d->prefs.getString(k,d) ?: d}},
                PdfLayoutOptions.count(prefs.getString(PdfLayoutOptions.COUNT,null)))
        }
        fun whiteBitmap(source:Bitmap):Bitmap=Bitmap.createBitmap(source.width,source.height,Bitmap.Config.ARGB_8888).apply{
            eraseColor(Color.WHITE)
            Canvas(this).drawBitmap(source,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            setHasAlpha(false)
        }
    }
    private data class Item(val key:String,val value:String,val image:Boolean,val placement:PdfLayoutOptions.Placement)
    private fun place(key:String)=placements[key] ?: PdfLayoutOptions.default(key,logoLeft)
    private val items:List<Item> by lazy {
        val values=linkedMapOf(
            "logo" to logo, "company" to extra["company"].orEmpty(),"registration" to extra["registration"].orEmpty(),
            "legal_address" to extra["legal_address"].orEmpty(),
            "first_name" to (extra["first_name"] ?: name),"last_name" to extra["last_name"].orEmpty(),
            "position" to position,"phone" to phone,"email" to email,"ui_language" to extra["ui_language"].orEmpty(),
            "header" to header,"footer" to footer,"signature" to signature)
        values.filterValues{it.isNotBlank()}.map{(key,value)->Item(key,value,key=="logo" || key=="signature",place(key))}
    }
    private fun text(item:Item)=when(item.key){
        "phone"->ContactLabels.phone(language)+": "+item.value
        "email"->ContactLabels.email(language)+": "+item.value
        "registration"->PdfLayoutLabels.get(language,2)+": "+item.value
        "ui_language"->Labels.text(language,21)+": "+item.value
        else->item.value
    }
    private fun layout(item:Item,width:Int,size:Float):StaticLayout {
        val value=text(item)
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{
            color=Color.rgb(35,47,45);textSize=size
            if(item.key in listOf("company","first_name","last_name"))typeface=Typeface.DEFAULT_BOLD
        }
        return StaticLayout.Builder.obtain(value,0,value.length,paint,width)
            .setAlignment(if(item.placement.right)Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).build()
    }
    // Keep PDF-recorded images alive until the export is complete (two small profile images).
    private val imageCache=mutableMapOf<String,Bitmap>()
    private fun imageHeight(item:Item)=if(item.key=="logo")48f else 42f
    private fun height(item:Item,width:Int,size:Float)=if(item.image)imageHeight(item)+6f else layout(item,width,size).height+4f
    private data class Band(val height:Float,val size:Float)
    private fun band(bottom:Boolean,number:Int):Band {
        // Reserve last-page items on potential last pages in both pagination passes.
        // This keeps the layout deterministic and prevents a last-page footer overlapping the report.
        val rows=items.filter{it.placement.bottom==bottom && (it.placement.pages!="first" || number==1)}
        if(rows.isEmpty())return Band(0f,10f)
        for(size in listOf(10f,9f,8f,7f)){
            val h=listOf(false,true).maxOf{right->rows.filter{it.placement.right==right}.sumOf{height(it,250,size).toDouble()}.toFloat()}
            if(h<=230f)return Band(h,size)
        }
        throw IllegalArgumentException("PDF profile too long for page layout")
    }
    fun bottom(number:Int):Float=779f-band(true,number).height
    // Compatibility accessor for existing call sites and tests.
    val bodyBottom:Float get()=bottom(1)
    private fun drawBand(canvas:Canvas,number:Int,total:Int,bottom:Boolean,y:Float,band:Band){
        for(right in listOf(false,true)){
            val x=if(right)309f else 36f
            var cursor=y
            for(item in items.filter{it.placement.bottom==bottom && it.placement.right==right && it.placement.visible(number,total)}){
                if(item.image){
                    val flattened=imageCache.getOrPut(item.key){
                        val bytes=Base64.decode(item.value,Base64.DEFAULT)
                        val bitmap=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
                        try{whiteBitmap(bitmap)}finally{bitmap.recycle()}
                    }
                    val h=imageHeight(item);val w=if(item.key=="logo")144f else 180f
                    val scale=minOf(w/flattened.width,h/flattened.height)
                    val left=if(right)x+250f-flattened.width*scale else x
                    canvas.drawBitmap(flattened,null,RectF(left,cursor,left+flattened.width*scale,cursor+flattened.height*scale),
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                }else{
                    val layout=layout(item,250,band.size)
                    canvas.save();canvas.translate(x,cursor);layout.draw(canvas);canvas.restore()
                }
                cursor+=height(item,250,band.size)
            }
        }
    }
    fun start(canvas:Canvas?,number:Int,total:Int=number):Float{
        val top=band(false,number);val bottom=band(true,number)
        val bodyTop=if(top.height==0f)36f else 27f+top.height+10f
        require(779f-bottom.height-bodyTop>=180f){"PDF profile leaves too little room for content"}
        if(canvas!=null){
            canvas.drawColor(Color.WHITE)
            val rule=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.LTGRAY;strokeWidth=.5f}
            val pagePaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.DKGRAY;textSize=10f}
            canvas.drawLine(36f,785f,559f,785f,rule)
            canvas.drawText("$number/$total",36f,810f,pagePaint)
            drawBand(canvas,number,total,false,27f,top)
            drawBand(canvas,number,total,true,779f-bottom.height,bottom)
            if(top.height>0f)canvas.drawLine(36f,bodyTop-5f,559f,bodyTop-5f,rule)
        }
        return bodyTop
    }
    // Signature is drawn by start(), with its own position and page selection.
    fun sign(canvas:Canvas)=Unit
}
