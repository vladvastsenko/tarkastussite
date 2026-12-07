package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*

internal object HandoverEvidence {
    fun editable(h:Handover,d:HandoverDefect,phase:String):Boolean =
        d.handoverId==h.id && phase in listOf("before","after") &&
        (h.decision=="draft" || (phase=="after" && d.closedDate==null))

    fun pages(rows:List<HandoverDefect>,photos:List<HandoverPhotoInfo>,lang:String, preserveDetail:(String)->Boolean={true},load:(String)->android.graphics.Bitmap):List<EstimatePdf.PhotoPage> {
        val byId=rows.associateBy{it.id}
        return photos.filter{it.defectId in byId}
            .sortedWith(compareBy<HandoverPhotoInfo>{it.defectId}.thenBy{if(it.phase=="before")0 else 1}.thenBy{it.createdAt}.thenBy{it.id})
            .map{photo->
                val d=byId.getValue(photo.defectId)
                val title=Labels.text(lang,if(photo.phase=="before")186 else 187)
                EstimatePdf.PhotoPage(title+" · "+d.location+" · "+d.description.take(300)+" · "+photo.createdAt.take(10)+" · "+d.id,preserveDetail(photo.id)){load(photo.id)}
            }
    }
}
