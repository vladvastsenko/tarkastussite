package fi.vladi.tarkastussite

import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.serialization.json.*

/** Only portable personal PDF preferences; never account, token or provider URI data. */
internal object BackupProfile {
    private const val P=PdfProfile.PREFIX
    private val texts=mapOf("profile_first_name" to 100,"profile_last_name" to 100,
        "profile_phone" to 64,"profile_email" to 254,P+"position" to 100,P+"header" to 240,P+"footer" to 240,P+"company" to 160,P+"registration" to 80,P+"legal_address" to 300)
    private val images=setOf(P+"logo",P+"signature")
    private val flags=listOf("first_name","last_name","phone","email","position","header","footer","logo","signature","name","company","registration","legal_address","ui_language").map{P+"show_"+it}.toSet()
    private val placementKeys=PdfLayoutOptions.fields.flatMap{key->listOf("side","vertical","pages").map{P+"place_"+key+"_"+it}}.toSet()
    private val keys=texts.keys+images+flags+placementKeys+setOf(P+"logo_side",PdfLayoutOptions.COUNT,PdfPhotoQuality.PREFERENCE)
    private fun validate(key:String,value:JsonPrimitive){
        require(key in keys)
        when{
            key in flags->require(!value.isString && value.booleanOrNull!=null)
            key in texts.keys->{
                require(value.isString && value.content.length<=texts.getValue(key))
                if(key=="profile_phone")require(SiteProfile.validPhone(value.content))
                if(key=="profile_email")require(SiteProfile.validEmail(value.content))
                require(value.content.none{it.isISOControl() && !(key in setOf(P+"header",P+"footer",P+"position",P+"legal_address") && it=='\n')})
            }
            key in images->{
                require(value.isString && value.content.length<=4*1024*1024)
                if(value.content.isNotEmpty()){
                    val bytes=Base64.decode(value.content,Base64.DEFAULT)
                    require(bytes.size in 1..3*1024*1024)
                    val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                    require(opts.outMimeType=="image/png" && opts.outWidth in 1..1024 && opts.outHeight in 1..1024)
                    val bitmap=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
                    bitmap.recycle()
                }
            }
            key==PdfLayoutOptions.COUNT->require(value.isString && value.content.toIntOrNull() in PdfLayoutOptions.counts)
            key==PdfPhotoQuality.PREFERENCE->require(value.isString && value.content in PdfPhotoQuality.entries.map{it.name})
            key.endsWith("_vertical")->require(value.isString && value.content in setOf("top","bottom"))
            key.endsWith("_pages")->require(value.isString && value.content in setOf("first","last","all","ends"))
            else->require(value.isString && value.content in setOf("left","right"))
        }
    }
    fun decode(raw:String):JsonObject{
        require(raw.length<=10*1024*1024)
        val values=fi.vladi.tarkastussite.tep.StrictJson.objectOf(raw.toByteArray(Charsets.UTF_8))
        for((key,value) in values){require(value is JsonPrimitive && value!==JsonNull);validate(key,value)}
        return values
    }
    fun snapshot(prefs:SharedPreferences):String{
        val all=prefs.all
        val values=buildJsonObject{
            for(key in keys.sorted()){
                when(val v=all[key]){
                    null->Unit
                    is String->put(key,v)
                    is Boolean->put(key,v)
                    else->error("Unsupported profile setting")
                }
            }
        }
        // Check the exact archived content before publishing it.
        return values.toString().also{decode(it)}
    }
    fun validateRestore(prefs:SharedPreferences,raw:String){
        val incoming=decode(raw)
        val current=prefs.all
        for((key,value) in incoming){
            val old=current[key] ?: continue
            val primitive=value.jsonPrimitive
            require(if(primitive.isString)old==primitive.content else old==primitive.boolean){"Profile setting conflict"}
        }
    }
    fun apply(prefs:SharedPreferences,editor:SharedPreferences.Editor,raw:String){
        validateRestore(prefs,raw)
        for((key,value) in decode(raw)){
            val v=value.jsonPrimitive
            if(v.isString)editor.putString(key,v.content) else editor.putBoolean(key,v.boolean)
        }
    }
}
