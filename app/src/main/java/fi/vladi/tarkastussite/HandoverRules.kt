package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate

internal object HandoverRules {
    val decisions=listOf("draft","accepted","reserved","rejected")
    private fun date(s:String):LocalDate?=if(s.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) runCatching{LocalDate.parse(s)}.getOrNull() else null
    fun valid(v:Handover):Boolean {
        val day=date(v.date) ?: return false
        if(v.projectId.isBlank() || v.title.isBlank() || v.participants.isBlank() || v.scope.isBlank() || v.decision !in decisions) return false
        if(v.decision=="draft") return v.decisionDate==null && v.decidedBy.isBlank() && v.decisionReference.isBlank()
        val decision=v.decisionDate?.let(::date) ?: return false
        return !decision.isBefore(day) && v.decidedBy.isNotBlank() && v.decisionReference.isNotBlank()
    }
    fun transition(old:Handover?,v:Handover,defects:List<HandoverDefect>):Boolean {
        if(old==null) return v.decision=="draft"
        if(old.decision!="draft" || old.id!=v.id || old.projectId!=v.projectId || old.date!=v.date || old.createdAt!=v.createdAt) return false
        if(defects.any{!validDefect(v,it)}) return false
        val day=v.decisionDate
        val openAtDecision=defects.any{it.closedDate==null || (day!=null && it.closedDate>day)}
        return when(v.decision) {
            "accepted" -> !openAtDecision
            "reserved" -> openAtDecision
            else -> true
        }
    }
    fun validDefect(h:Handover,v:HandoverDefect):Boolean {
        val start=date(h.date) ?: return false
        if(v.handoverId!=h.id || v.location.isBlank() || v.description.isBlank() || v.action.isBlank() || v.responsible.isBlank()) return false
        val due=v.dueDate?.let{date(it) ?: return false}
        if(due!=null && due.isBefore(start)) return false
        val closed=v.closedDate?.let{date(it) ?: return false}
        return if(closed==null) v.verifiedBy.isBlank() && v.closureNote.isBlank()
        else !closed.isBefore(start) && v.verifiedBy.isNotBlank() && v.closureNote.isNotBlank()
    }
    fun defectTransition(h:Handover,old:HandoverDefect?,v:HandoverDefect):Boolean {
        if(old==null) return h.decision=="draft"
        if(old.id!=v.id || old.handoverId!=v.handoverId || old.createdAt!=v.createdAt) return false
        if(h.decision=="draft") return true
        if(old.closedDate!=null || v.closedDate==null || v.closedDate<(h.decisionDate ?: return false)) return false
        return old==v.copy(closedDate=old.closedDate,verifiedBy=old.verifiedBy,closureNote=old.closureNote,modifiedAt=old.modifiedAt)
    }
    fun overdue(v:HandoverDefect,today:LocalDate)=v.closedDate==null && v.dueDate?.let{date(it)?.isBefore(today)}==true
    fun openAtDecision(h:Handover,v:HandoverDefect)=h.decisionDate?.let{v.closedDate==null || v.closedDate>it}
}
