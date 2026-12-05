package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import java.time.LocalDate

internal object PurchaseRules {
    val statuses=listOf("planned","ordered","canceled")
    private fun date(s:String):LocalDate?=if(s.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) runCatching{LocalDate.parse(s)}.getOrNull() else null
    fun amounts(v:PurchaseItem):EstimateMath.Amounts?=EstimateMath.amounts(EstimateLine(
        estimateId=v.id,description=v.description,category="material",quantity=v.quantity,unit=v.unit,costPerUnit=v.unitCost,markupPercent="0",vatPercent=v.vatPercent),v.currency)
    fun valid(v:PurchaseItem):Boolean {
        val start=date(v.date) ?: return false
        val expected=v.expectedDate?.let{date(it) ?: return false}
        return v.projectId.isNotBlank() && v.supplierId.isNotBlank() && v.status in statuses &&
            (expected==null || !expected.isBefore(start)) && amounts(v)!=null
    }
    private fun quantity(raw:String)=requireNotNull(EstimateMath.decimal(raw))
    fun accepted(rows:List<PurchaseDelivery>)=rows.fold(BigDecimal.ZERO){a,v->a+quantity(v.accepted)}
    fun rejected(rows:List<PurchaseDelivery>)=rows.fold(BigDecimal.ZERO){a,v->a+quantity(v.rejected)}
    fun remaining(v:PurchaseItem,rows:List<PurchaseDelivery>)=quantity(v.quantity)-accepted(rows)
    fun next(old:PurchaseItem?,rows:List<PurchaseDelivery>):List<String> = when(old?.status) {
        null -> listOf("planned")
        "planned" -> statuses
        "ordered" -> if(rows.isEmpty()) listOf("ordered","canceled") else listOf("ordered")
        else -> emptyList()
    }
    fun transition(old:PurchaseItem?,v:PurchaseItem,rows:List<PurchaseDelivery>):Boolean {
        if(v.status !in next(old,rows)) return false
        if(old==null) return true
        if(old.id!=v.id || old.createdAt!=v.createdAt) return false
        if(old.status=="planned") return true
        return old==v.copy(status=old.status,expectedDate=old.expectedDate,notes=old.notes,modifiedAt=old.modifiedAt)
    }
    fun validDelivery(v:PurchaseItem,d:PurchaseDelivery,rows:List<PurchaseDelivery>):Boolean {
        val day=date(d.date) ?: return false
        val start=date(v.date) ?: return false
        val a=EstimateMath.decimal(d.accepted) ?: return false
        val r=EstimateMath.decimal(d.rejected) ?: return false
        return d.purchaseId==v.id && v.status=="ordered" && !day.isBefore(start) && d.receivedBy.isNotBlank() &&
            d.reference.isNotBlank() && a+r>BigDecimal.ZERO && a+r<=remaining(v,rows) &&
            (r.signum()==0 || d.notes.isNotBlank())
    }
    fun overdue(v:PurchaseItem,rows:List<PurchaseDelivery>,today:LocalDate):Boolean =
        v.status=="ordered" && remaining(v,rows)>BigDecimal.ZERO && v.expectedDate?.let{date(it)?.isBefore(today)}==true
}
