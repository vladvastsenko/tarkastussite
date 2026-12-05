package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate

internal object WarrantyRules {
    val kinds=listOf("claim","inspection")
    private fun date(s:String):LocalDate?=if(s.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) runCatching{LocalDate.parse(s)}.getOrNull() else null
    fun valid(v:Warranty):Boolean {
        val start=date(v.startDate) ?: return false
        val end=date(v.endDate) ?: return false
        return v.projectId.isNotBlank() && v.title.isNotBlank() && v.scope.isNotBlank() && v.provider.isNotBlank() && v.reference.isNotBlank() && !end.isBefore(start)
    }
    fun period(v:Warranty,today:LocalDate):Int=when {
        today<requireNotNull(date(v.startDate))->0
        today>requireNotNull(date(v.endDate))->2
        else->1
    }
    fun validEvent(w:Warranty,v:WarrantyEvent):Boolean {
        val day=date(v.date) ?: return false
        if(v.warrantyId!=w.id || v.kind !in kinds || v.location.isBlank() || v.description.isBlank() || v.responsible.isBlank() || v.action.isBlank()) return false
        val due=v.dueDate?.let{date(it) ?: return false}
        if(due!=null && due.isBefore(day)) return false
        val closed=v.closedDate?.let{date(it) ?: return false}
        return if(closed==null) v.verifiedBy.isBlank() && v.closureNote.isBlank()
        else !closed.isBefore(day) && v.verifiedBy.isNotBlank() && v.closureNote.isNotBlank()
    }
    fun transition(old:WarrantyEvent?,v:WarrantyEvent):Boolean {
        if(old==null) return true
        if(old.id!=v.id || old.warrantyId!=v.warrantyId || old.createdAt!=v.createdAt) return false
        if(old.closedDate!=null) return false
        return old.kind==v.kind && old.date==v.date
    }
    fun overdue(v:WarrantyEvent,today:LocalDate)=v.closedDate==null && v.dueDate?.let{date(it)?.isBefore(today)}==true
}
