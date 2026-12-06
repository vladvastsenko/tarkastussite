package fi.vladi.tarkastussite

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

internal object ReceiptParser {
    data class Suggestion(val date:String?,val gross:String?,val vat:String?,val net:String?,val currency:String?)
    private val total=Regex("^(?:grand\\s+total|total\\s+(?:due|incl\\.?\\s*vat)|total|yhteensä|maksettava|loppusumma|kokku|tasuda|summa|att betala|summa att betala|zu zahlen|gesamtbetrag|total ttc|importe total|totale|razem|suma|celkem|итого|разом)\\s*[:=]?\\s*(.*)$",RegexOption.IGNORE_CASE)
    private val vat=Regex("^(?:vat(?:\\s+(?:total|amount))?|total\\s+vat|alv(?:\\s+(?:yhteensä|määrä))?|käibemaks|km|moms|mwst\\.?|ust\\.?|tva|iva|pdv|ddv|dph|pvm|pvn|ндс|пдв)\\s*[:=]?\\s*(.*)$",RegexOption.IGNORE_CASE)
    private val number=Regex("^\\s*(?:EUR|€|GBP|£|SEK|NOK|DKK|PLN|CZK|RON|HUF|CHF|BGN|ISK|UAH|RUB|₽)?\\s*([0-9]{1,9}(?:[.,][0-9]{2})?)\\s*(?:EUR|€|GBP|£|SEK|NOK|DKK|PLN|CZK|RON|HUF|CHF|BGN|ISK|UAH|RUB|₽)?\\s*$",RegexOption.IGNORE_CASE)
    private val decimalWithCents=Regex("[0-9]{1,9}[.,][0-9]{2}")
    private val iso=Regex("(?<![0-9])([0-9]{4})-([0-9]{2})-([0-9]{2})(?![0-9])")
    private val dmy=Regex("(?<![0-9])([0-9]{1,2})[.]([0-9]{1,2})[.]([0-9]{4})(?![0-9])")
    private fun amount(s:String):BigDecimal? {
        val token=number.matchEntire(s)?.groupValues?.get(1) ?: return null
        // Bare integers may be counts or tax rates. Require two decimal places.
        if(!decimalWithCents.matches(token)) return null
        return token.replace(',','.').toBigDecimalOrNull()
    }
    private fun amounts(lines:List<String>,pattern:Regex):BigDecimal? {
        val candidates=mutableSetOf<BigDecimal>()
        for((i,line) in lines.withIndex()) {
            val m=pattern.matchEntire(line) ?: continue
            val rest=m.groupValues[1].trim()
            val n=if(rest.isEmpty()) lines.getOrNull(i+1)?.let(::amount) else amount(rest)
            if(n!=null) candidates.add(n)
        }
        return candidates.singleOrNull()
    }
    fun parse(text:String):Suggestion {
        val lines=text.take(100_000).lineSequence().map{it.trim()}.filter{it.isNotBlank()}.take(2000).toList()
        val dates=mutableSetOf<LocalDate>()
        for(line in lines) {
            iso.findAll(line).forEach { m -> runCatching { LocalDate.of(m.groupValues[1].toInt(),m.groupValues[2].toInt(),m.groupValues[3].toInt()) }.getOrNull()?.let{dates.add(it)} }
            dmy.findAll(line).forEach { m -> runCatching { LocalDate.of(m.groupValues[3].toInt(),m.groupValues[2].toInt(),m.groupValues[1].toInt()) }.getOrNull()?.let{dates.add(it)} }
        }
        val currencyCandidates=mutableSetOf<String>()
        val upper=lines.joinToString("\n").uppercase(Locale.ROOT)
        for(code in EstimateMath.currencies) if(Regex("(?<![A-Z])"+code+"(?![A-Z])").containsMatchIn(upper)) currencyCandidates.add(code)
        if('€' in upper) currencyCandidates.add("EUR")
        if('£' in upper) currencyCandidates.add("GBP")
        if('₽' in upper) currencyCandidates.add("RUB")
        val gross=amounts(lines,total)?.takeIf{it>BigDecimal.ZERO}
        val tax=amounts(lines,vat)?.takeIf{it>=BigDecimal.ZERO && gross!=null && it<gross}
        val net=if(gross!=null && tax!=null) gross-tax else null
        return Suggestion(dates.singleOrNull()?.toString(),gross?.toPlainString(),tax?.toPlainString(),net?.toPlainString(),currencyCandidates.singleOrNull())
    }
}
