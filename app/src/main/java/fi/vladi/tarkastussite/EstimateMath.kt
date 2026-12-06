package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

internal object EstimateMath {
    val currencies=listOf("EUR","GBP","SEK","NOK","DKK","PLN","CZK","RON","HUF","CHF","BGN","ISK","UAH","RUB")
    fun defaultCurrency(saved:String?):String=saved?.takeIf{it in currencies} ?: "EUR"
    val categories=listOf("labor","material","equipment","subcontract","other")
    private val zero=BigDecimal.ZERO
    private val hundred=BigDecimal("100")
    fun decimal(raw:String):BigDecimal? {
        val normalized=raw.trim().replace(',','.')
        if(!normalized.matches(Regex("[0-9]{1,9}([.][0-9]{1,4})?"))) return null
        return normalized.toBigDecimalOrNull()
    }
    private fun date(value:String):LocalDate? =
        if(value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) runCatching { LocalDate.parse(value) }.getOrNull() else null
    fun valid(value:Estimate):Boolean {
        val start=date(value.date) ?: return false
        val end=value.validUntil?.let { date(it) ?: return false }
        return value.title.isNotBlank() && value.projectId.isNotBlank() && value.currency in currencies && (end==null || !end.isBefore(start))
    }
    data class Amounts(val cost:BigDecimal,val net:BigDecimal,val vat:BigDecimal) {
        val gross:BigDecimal get()=net+vat
        val profit:BigDecimal get()=net-cost
        operator fun plus(other:Amounts)=Amounts(cost+other.cost,net+other.net,vat+other.vat)
    }
    // ISK uses zero minor digits; other supported currencies use two accounting digits.
    fun scale(currency:String):Int=if(currency=="ISK") 0 else 2
    private fun round(value:BigDecimal,currency:String)=value.setScale(scale(currency),RoundingMode.HALF_UP)
    fun amounts(line:EstimateLine,currency:String="EUR"):Amounts? {
        if(currency !in currencies || line.description.isBlank() || line.unit.isBlank() || line.category !in categories) return null
        val q=decimal(line.quantity) ?: return null
        val price=decimal(line.costPerUnit) ?: return null
        val markup=decimal(line.markupPercent) ?: return null
        val vat=decimal(line.vatPercent) ?: return null
        if(q<=zero || markup>BigDecimal("10000") || vat>hundred) return null
        val raw=q*price
        val cost=round(raw,currency)
        val net=round(raw*(BigDecimal.ONE+markup.movePointLeft(2)),currency)
        return Amounts(cost,net,round(net*vat.movePointLeft(2),currency))
    }
    fun total(lines:List<EstimateLine>,currency:String):Amounts =
        lines.fold(Amounts(round(zero,currency),round(zero,currency),round(zero,currency))) { a,line -> a+requireNotNull(amounts(line,currency)) }
    fun money(value:BigDecimal,currency:String):String=round(value,currency).toPlainString()+" "+currency
}
