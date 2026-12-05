package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*

internal object ChangeDocument {
    fun create(estimate:Estimate,value:ChangeOrder,project:Project,client:Client?,language:String):List<String> {
        require(ChangeRules.valid(value) && value.estimateId==estimate.id && value.currency==estimate.currency && project.id==estimate.projectId)
        fun t(key:Int)=Labels.text(language,key)
        val amount=requireNotNull(ChangeRules.amount(value))
        fun money(v:java.math.BigDecimal)=EstimateMath.money(v,value.currency)
        return buildList {
            add(t(112+ChangeRules.kinds.indexOf(value.kind))+" — "+value.title)
            add(value.date+" · "+value.id)
            add(t(86)+": "+estimate.title)
            add(t(1)+": "+project.name+" · "+project.street+" "+project.city)
            client?.let { add(t(0)+": "+it.name) }
            add(t(65)+": "+t(114+ChangeRules.statuses.indexOf(value.status)))
            add(t(118)+": "+value.description)
            add(t(119)+": "+money(amount.net))
            add(t(98)+" "+value.vatPercent+"%: "+money(amount.vat))
            add(t(101)+": "+money(amount.gross))
            value.decisionDate?.let {
                add(t(120)+": "+it); add(t(121)+": "+value.decidedBy); add(t(122)+": "+value.decisionReference)
                add(t(127))
            }
        }
    }
}
