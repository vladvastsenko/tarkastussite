package fi.vladi.tarkastussite
import fi.vladi.tarkastussite.data.*

internal object HandoverDocument {
    fun create(project:Project,client:Client?,h:Handover,rows:List<HandoverDefect>,lang:String):List<String> {
        require(project.id==h.projectId && HandoverRules.valid(h) && rows.all{HandoverRules.validDefect(h,it)})
        fun t(k:Int)=Labels.text(lang,k)
        return buildList {
            add(t(207)+" — "+h.title);add(h.date+" · "+h.id);add(project.name+" · "+project.street+" "+project.city)
            client?.let{add(t(0)+": "+it.name)}
            add(t(174)+": "+h.participants);add(t(175)+": "+h.scope);add(h.notes)
            add(t(65)+": "+t(210+HandoverRules.decisions.indexOf(h.decision)))
            h.decisionDate?.let{add(t(120)+": "+it);add(t(121)+": "+h.decidedBy);add(t(122)+": "+h.decisionReference);add(t(127))}
            add(t(189)+": "+rows.count{it.closedDate==null})
            for(v in rows) {
                add(v.id+" · "+v.location+" · "+v.description);add(t(177)+": "+v.action);add(t(30)+": "+v.responsible)
                v.dueDate?.let{add(t(178)+": "+it)}
                HandoverRules.openAtDecision(h,v)?.let{add(t(215)+": "+t(if(it)182 else 69))}
                add(v.closedDate?.let{t(180)+": "+it} ?: t(182))
                if(v.closedDate!=null){add(t(214)+": "+v.verifiedBy);add(t(181)+": "+v.closureNote)}
            }
        }
    }
}
