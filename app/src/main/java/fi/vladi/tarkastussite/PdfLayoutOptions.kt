package fi.vladi.tarkastussite

internal object PdfLayoutOptions {
    val fields=listOf("first_name","last_name","phone","email","position","company","registration","legal_address","ui_language","logo","header","footer","signature")
    val counts=listOf(1,2,4,6,9)
    const val COUNT="pdf_profile_photo_count"
    data class Placement(val right:Boolean=false,val bottom:Boolean=false,val pages:String="all"){
        fun visible(number:Int,total:Int)=when(pages){
            "first"->number==1
            "last"->number==total
            "ends"->number==1 || number==total
            else->true
        }
    }
    fun default(key:String,logoLeft:Boolean=false)=Placement(
        right=key=="logo" && !logoLeft,
        bottom=key=="footer" || key=="signature",
        pages=if(key=="signature")"last" else "all")
    fun read(key:String,logoLeft:Boolean=false,read:(String,String)->String):Placement{
        val d=default(key,logoLeft)
        val p="pdf_profile_place_"+key+"_"
        return Placement(read(p+"side",if(d.right)"right" else "left")=="right",
            read(p+"vertical",if(d.bottom)"bottom" else "top")=="bottom",
            read(p+"pages",d.pages).takeIf{it in listOf("first","last","all","ends")} ?: d.pages)
    }
    fun count(raw:String?)=raw?.toIntOrNull()?.takeIf{it in counts} ?: 4
}
