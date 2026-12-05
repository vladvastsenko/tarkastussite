package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.ChangeOrder
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

internal object ChangeRules {
    val kinds=listOf("extra","change")
    val statuses=listOf("draft","proposed","approved","rejected")
    private fun date(value:String):LocalDate? =
        if(value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) runCatching { LocalDate.parse(value) }.getOrNull() else null
    fun signed(raw:String):BigDecimal? {
        val s=raw.trim()
        return if(s.startsWith("-")) EstimateMath.decimal(s.drop(1))?.negate() else EstimateMath.decimal(s)
    }
    data class Amount(val net:BigDecimal,val vat:BigDecimal) {
        val gross:BigDecimal get()=net+vat
        operator fun plus(other:Amount)=Amount(net+other.net,vat+other.vat)
    }
    fun amount(value:ChangeOrder):Amount? {
        if(value.currency !in EstimateMath.currencies || value.kind !in kinds) return null
        val net=signed(value.net) ?: return null
        val rate=EstimateMath.decimal(value.vatPercent) ?: return null
        if(rate>BigDecimal("100") || (value.kind=="extra" && net<=BigDecimal.ZERO)) return null
        val rounded=net.setScale(EstimateMath.scale(value.currency),RoundingMode.HALF_UP)
        if(value.kind=="extra" && rounded<=BigDecimal.ZERO) return null
        return Amount(rounded,(rounded*rate.movePointLeft(2)).setScale(EstimateMath.scale(value.currency),RoundingMode.HALF_UP))
    }
    fun valid(value:ChangeOrder):Boolean {
        val start=date(value.date) ?: return false
        if(value.title.isBlank() || value.description.isBlank() || value.estimateId.isBlank() || value.status !in statuses || amount(value)==null) return false
        return if(value.status in listOf("approved","rejected")) {
            val decision=value.decisionDate?.let(::date) ?: return false
            !decision.isBefore(start) && value.decidedBy.isNotBlank() && value.decisionReference.isNotBlank()
        } else value.decisionDate==null && value.decidedBy.isBlank() && value.decisionReference.isBlank()
    }
    fun next(old:ChangeOrder?):List<String> = when(old?.status) {
        null -> listOf("draft")
        "draft" -> listOf("draft","proposed")
        "proposed" -> listOf("proposed","approved","rejected")
        else -> emptyList()
    }
    fun transition(old:ChangeOrder?,value:ChangeOrder):Boolean {
        if(value.status !in next(old)) return false
        if(old==null) return true
        if(old.id!=value.id || old.estimateId!=value.estimateId || old.currency!=value.currency || old.createdAt!=value.createdAt) return false
        if(old.status=="draft") return true
        return old==value.copy(status=old.status,decisionDate=old.decisionDate,decidedBy=old.decidedBy,decisionReference=old.decisionReference,modifiedAt=old.modifiedAt)
    }
    fun total(values:List<ChangeOrder>,estimateId:String,currency:String,status:String):Amount {
        require(currency in EstimateMath.currencies && status in statuses)
        val zero=BigDecimal.ZERO.setScale(EstimateMath.scale(currency))
        return values.filter{it.estimateId==estimateId && it.status==status}.fold(Amount(zero,zero)) { a,v ->
            require(v.currency==currency)
            a+requireNotNull(amount(v))
        }
    }
}
