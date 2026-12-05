package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

internal object FinanceMath {
    val directions=listOf("income","expense")
    fun money(raw:String,currency:String):BigDecimal? {
        if(currency !in EstimateMath.currencies)return null
        val n=EstimateMath.decimal(raw) ?: return null
        return runCatching { n.setScale(EstimateMath.scale(currency),RoundingMode.UNNECESSARY) }.getOrNull()
    }
    fun valid(v:FinancialEntry):Boolean {
        if(v.currency !in EstimateMath.currencies || v.direction !in directions || v.category !in EstimateMath.categories ||
            v.description.isBlank() || v.projectId.isBlank() || !v.date.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) ||
            runCatching { LocalDate.parse(v.date) }.isFailure) return false
        val net=money(v.net,v.currency) ?: return false
        val vat=money(v.vat,v.currency) ?: return false
        return net>BigDecimal.ZERO && vat<=net
    }
    data class Total(val net:BigDecimal,val vat:BigDecimal) {
        val gross:BigDecimal get()=net+vat
    }
    data class Balance(val income:Total,val expense:Total) {
        val net:BigDecimal get()=income.net-expense.net
        val gross:BigDecimal get()=income.gross-expense.gross
        val margin:BigDecimal? get()=if(income.net.signum()==0) null else net.multiply(BigDecimal("100")).divide(income.net,2,RoundingMode.HALF_UP)
    }
    fun select(entries:List<FinancialEntry>,project:String,currency:String)=entries.filter{it.projectId==project && it.currency==currency}
    fun balance(entries:List<FinancialEntry>,project:String,currency:String):Balance {
        require(currency in EstimateMath.currencies)
        val selected=select(entries,project,currency)
        require(selected.all(::valid))
        val zero=BigDecimal.ZERO.setScale(EstimateMath.scale(currency))
        fun sum(direction:String):Total {
            val group=selected.filter{it.direction==direction}
            return group.fold(Total(zero,zero)){a,v ->
                require(valid(v)); Total(a.net+requireNotNull(money(v.net,currency)),a.vat+requireNotNull(money(v.vat,currency)))
            }
        }
        return Balance(sum("income"),sum("expense"))
    }
}
