package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*

internal object EstimateDocument {
    /** Only explicitly selected customer-visible fields enter an offer. */
    fun create(estimate:Estimate,lines:List<EstimateLine>,project:Project,client:Client?,language:String,offer:Boolean):List<String> {
        require(EstimateMath.valid(estimate) && lines.isNotEmpty() && lines.all{it.estimateId==estimate.id} && project.id==estimate.projectId)
        fun t(key:Int)=Labels.text(language,key)
        fun money(value:java.math.BigDecimal)=EstimateMath.money(value,estimate.currency)
        val total=EstimateMath.total(lines,estimate.currency)
        return buildList {
            add(t(if(offer) 103 else 104)+" — "+estimate.title)
            add(estimate.date)
            add(t(1)+": "+project.name+" · "+listOf(project.street,project.city,project.country).filter{it.isNotBlank()}.joinToString(", "))
            client?.let { add(t(0)+": "+it.name) }
            estimate.validUntil?.let { add(t(107)+": "+it) }
            lines.forEachIndexed { index,line ->
                val a=requireNotNull(EstimateMath.amounts(line,estimate.currency))
                add("${index+1}. ${line.description} — ${t(89+EstimateMath.categories.indexOf(line.category))}")
                add(line.quantity+" "+line.unit+" · "+t(99)+": "+money(a.net)+" · "+t(98)+" "+line.vatPercent+"%: "+money(a.vat)+" · "+t(101)+": "+money(a.gross))
                if(!offer) add(t(96)+": "+money(a.cost)+" · "+t(97)+": "+line.markupPercent+"% · "+t(102)+": "+money(a.profit))
            }
            if(!offer) { add(t(96)+": "+money(total.cost)); add(t(102)+": "+money(total.profit)) }
            add(t(99)+": "+money(total.net))
            add(t(100)+": "+money(total.vat))
            lines.groupBy { requireNotNull(EstimateMath.decimal(it.vatPercent)).stripTrailingZeros() }.toSortedMap().forEach { (rate,group) ->
                add(t(98)+" "+rate.toPlainString()+"%: "+money(EstimateMath.total(group,estimate.currency).vat))
            }
            add(t(101)+": "+money(total.gross))
            if(estimate.terms.isNotBlank()) add(t(108)+": "+estimate.terms)
        }
    }
}
