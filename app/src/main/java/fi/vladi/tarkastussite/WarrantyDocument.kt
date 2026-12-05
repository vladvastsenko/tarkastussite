package fi.vladi.tarkastussite
import fi.vladi.tarkastussite.data.*

internal object WarrantyDocument {
    fun create(project:Project,w:Warranty,rows:List<WarrantyEvent>,lang:String):List<String> {
        require(project.id==w.projectId && WarrantyRules.valid(w) && rows.all{WarrantyRules.validEvent(w,it)})
        fun t(k:Int)=Labels.text(lang,k)
        return buildList {
            add(t(217)+" — "+w.title);add(w.id);add(project.name+" · "+project.street+" "+project.city)
            add(t(175)+": "+w.scope);add(t(222)+": "+w.provider);add(t(122)+": "+w.reference)
            add(t(72)+": "+w.startDate);add(t(73)+": "+w.endDate);add(w.notes);add(t(227))
            for(v in rows) {
                add(t(220+WarrantyRules.kinds.indexOf(v.kind))+" · "+v.date+" · "+v.id);add(v.location+" · "+v.description)
                add(t(30)+": "+v.responsible);add(t(177)+": "+v.action);v.dueDate?.let{add(t(178)+": "+it)}
                add(v.closedDate?.let{t(180)+": "+it} ?: t(182));if(v.closedDate!=null){add(t(214)+": "+v.verifiedBy);add(t(181)+": "+v.closureNote)}
            }
        }
    }
}
