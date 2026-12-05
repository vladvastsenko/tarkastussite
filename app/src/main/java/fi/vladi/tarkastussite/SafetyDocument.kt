package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*

internal object SafetyDocument {
    fun create(project:Project,round:SafetyRound,counts:List<SafetyCount>,findings:List<SafetyFinding>,language:String):List<String> {
        require(project.id==round.projectId && SafetyRules.valid(round) && counts.all{SafetyRules.validCount(round,it)} && findings.all{SafetyRules.validFinding(round,it)})
        fun t(k:Int)=Labels.text(language,k)
        fun score(values:List<SafetyCount>):String {
            val s=SafetyRules.score(values)
            return t(157)+": "+s.correct+" · "+t(158)+": "+s.incorrect+" · "+t(159)+": "+(s.percent?.toPlainString()?.plus("%") ?: "—")
        }
        return buildList {
            add(t(153)+" — "+round.method);add(round.date+" · "+round.id);add(project.name+" · "+project.street+" "+project.city)
            add(t(174)+": "+round.participants);add(t(175)+": "+round.scope);add(round.notes);add(score(counts));add(t(184))
            SafetyRules.categories(round.method).forEach { category ->
                val rows=counts.filter{it.category==category}
                add(t(SafetyRules.categoryKey(round.method,category))+" — "+score(rows))
                rows.forEach { add(it.zone+" · "+score(listOf(it))) }
            }
            add(t(173))
            findings.forEach { f ->
                add(f.zone+" · "+t(SafetyRules.categoryKey(round.method,f.category))+" · "+f.description)
                if(f.immediateDanger) add(t(179)+": "+t(185))
                add(t(177)+": "+f.action);add(t(30)+": "+f.responsible)
                f.dueDate?.let{add(t(178)+": "+it)}
                add(f.closedDate?.let{t(180)+": "+it} ?: t(182));if(f.closureNote.isNotBlank()) add(t(181)+": "+f.closureNote)
            }
        }
    }
}
