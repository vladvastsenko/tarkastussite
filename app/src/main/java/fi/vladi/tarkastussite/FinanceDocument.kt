package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal

internal object FinanceDocument {
    fun create(project:Project,currency:String,entries:List<FinancialEntry>,estimate:Estimate?,lines:List<EstimateLine>,changes:List<ChangeOrder>,language:String):List<String> {
        require(estimate==null || (estimate.projectId==project.id && estimate.currency==currency))
        val selected=FinanceMath.select(entries,project.id,currency)
        val a=FinanceMath.balance(selected,project.id,currency)
        fun t(k:Int)=Labels.text(language,k)
        fun money(v:BigDecimal)=EstimateMath.money(v,currency)
        return buildList {
            add(t(128)+" — "+project.name); add(currency)
            add(t(129)+": "+money(a.income.net)); add(t(130)+": "+money(a.expense.net))
            add(t(131)+": "+money(a.net)); add(t(132)+": "+money(a.gross)); add(t(133)+": "+(a.margin?.toPlainString()?.plus("%") ?: "—"))
            if(estimate!=null) {
                val plan=EstimateMath.total(lines.filter{it.estimateId==estimate.id},currency)
                val approved=ChangeRules.total(changes,estimate.id,currency,"approved")
                add(estimate.title); add(t(139)+": "+money(plan.cost)); add(t(140)+": "+money(plan.cost-a.expense.net)); add(t(126)+": "+money(plan.gross+approved.gross))
            }
            add(t(141))
            for(e in selected) {
                add(e.date+" · "+t(129+FinanceMath.directions.indexOf(e.direction))+" · "+t(89+EstimateMath.categories.indexOf(e.category))+" · "+e.description)
                val net=requireNotNull(FinanceMath.money(e.net,currency))
                val vat=requireNotNull(FinanceMath.money(e.vat,currency))
                add(listOf(e.counterparty,e.reference,t(99)+": "+money(net),t(100)+": "+money(vat),t(101)+": "+money(net+vat)).filter{it.isNotBlank()}.joinToString(" · "))
            }
        }
    }
}
