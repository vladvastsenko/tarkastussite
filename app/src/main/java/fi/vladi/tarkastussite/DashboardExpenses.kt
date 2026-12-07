package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.FinancialEntry
import fi.vladi.tarkastussite.data.Project
import java.math.BigDecimal
import java.time.LocalDate

/** Posted expenses only. Totals include VAT and retain the original currency. */
internal object DashboardExpenses {
    data class ProjectExpenses(val project:Project,val totals:Map<String,BigDecimal>)
    data class Summary(val today:Map<String,BigDecimal>,val projects:List<ProjectExpenses>)

    fun calculate(projects:List<Project>,entries:List<FinancialEntry>,today:LocalDate,activeProjectId:String?):Summary {
        val known=projects.associateBy{it.id}
        val byProject=mutableMapOf<String,MutableMap<String,BigDecimal>>()
        val daily=mutableMapOf<String,BigDecimal>()
        val date=today.toString()
        fun add(totals:MutableMap<String,BigDecimal>,currency:String,amount:BigDecimal){
            totals[currency]=(totals[currency] ?: BigDecimal.ZERO)+amount
        }
        for(entry in entries){
            if(entry.direction!="expense" || entry.projectId !in known || !FinanceMath.valid(entry))continue
            val amount=requireNotNull(FinanceMath.money(entry.net,entry.currency))+
                requireNotNull(FinanceMath.money(entry.vat,entry.currency))
            add(byProject.getOrPut(entry.projectId){mutableMapOf()},entry.currency,amount)
            if(entry.date==date && (activeProjectId==null || entry.projectId==activeProjectId))
                add(daily,entry.currency,amount)
        }
        val rows=byProject.map{(id,totals)->ProjectExpenses(known.getValue(id),totals.toSortedMap())}
            .sortedWith(compareBy<ProjectExpenses>{it.project.name.lowercase(java.util.Locale.ROOT)}
                .thenBy{it.project.street}.thenBy{it.project.id})
        return Summary(daily.toSortedMap(),rows)
    }

    fun render(totals:Map<String,BigDecimal>):String=
        totals.entries.joinToString(" · "){(currency,value)->EstimateMath.money(value,currency)}
}

internal object DashboardExpenseLabels {
    data class Text(val today:String,val byProject:String,val vat:String)
    private val rows=mapOf(
        "en" to Text("Expenses today","Expenses by project","Including VAT"),
        "fi" to Text("Menot tänään","Menot kohteittain","Sisältää ALV:n"),
        "sv" to Text("Utgifter i dag","Utgifter per projekt","Inklusive moms"),
        "nb" to Text("Utgifter i dag","Utgifter per prosjekt","Inkludert mva."),
        "da" to Text("Udgifter i dag","Udgifter pr. projekt","Inklusive moms"),
        "et" to Text("Tänased kulud","Kulud objektide kaupa","Sisaldab käibemaksu"),
        "lv" to Text("Šodienas izdevumi","Izdevumi pa projektiem","Ar PVN"),
        "lt" to Text("Šiandienos išlaidos","Išlaidos pagal projektą","Su PVM"),
        "ru" to Text("Расходы сегодня","Расходы по объектам","С НДС"),
        "fr" to Text("Dépenses du jour","Dépenses par chantier","TVA comprise"),
        "es" to Text("Gastos de hoy","Gastos por obra","IVA incluido"),
        "it" to Text("Spese di oggi","Spese per cantiere","IVA inclusa"),
        "de" to Text("Heutige Ausgaben","Ausgaben nach Projekt","Inklusive MwSt."),
        "pl" to Text("Dzisiejsze wydatki","Wydatki według projektów","Z VAT"),
        "pt" to Text("Despesas de hoje","Despesas por obra","IVA incluído"),
        "cs" to Text("Dnešní výdaje","Výdaje podle staveb","Včetně DPH"),
        "ro" to Text("Cheltuielile de azi","Cheltuieli pe șantier","TVA inclus"),
        "hu" to Text("Mai kiadások","Kiadások projektenként","Áfával együtt"),
        "el" to Text("Σημερινά έξοδα","Έξοδα ανά έργο","Με ΦΠΑ"),
        "sk" to Text("Dnešné výdavky","Výdavky podľa stavieb","Vrátane DPH"),
        "bg" to Text("Разходи днес","Разходи по обекти","С ДДС"),
        "hr" to Text("Današnji troškovi","Troškovi po projektu","S PDV-om"),
        "sl" to Text("Današnji stroški","Stroški po projektih","Z DDV"),
        "uk" to Text("Витрати сьогодні","Витрати за об’єктами","З ПДВ"),
        "is" to Text("Útgjöld í dag","Útgjöld eftir verkum","Með VSK")
    )
    fun get(language:String):Text=rows[language] ?: rows.getValue("en")
    fun complete()=rows.keys==Labels.names.keys && rows.values.all{
        it.today.isNotBlank() && it.byProject.isNotBlank() && it.vat.isNotBlank()
    }
}
