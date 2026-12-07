package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.FinancialEntry
import fi.vladi.tarkastussite.data.SiteTask
import fi.vladi.tarkastussite.data.WorkShift
import java.math.BigDecimal
import java.time.LocalDate

/** Recorded data only: never combine currencies or add procurement to posted expenses. */
internal object ProjectChartData {
    data class Finance(val income:BigDecimal,val expenses:BigDecimal,val categories:List<BigDecimal>,val week:List<Pair<LocalDate,BigDecimal>>) {
        companion object { fun empty()=Finance(BigDecimal.ZERO,BigDecimal.ZERO,List(5){BigDecimal.ZERO},emptyList()) }
    }
    data class Result(val taskCounts:List<Int>,val overdue:Int,val hours:List<Pair<LocalDate,Long>>,val finances:Map<String,Finance>)
    fun calculate(projectId:String,today:LocalDate,tasks:List<SiteTask>,shifts:List<WorkShift>,entries:List<FinancialEntry>):Result {
        val projectTasks=tasks.filter{it.projectId==projectId}.distinctBy{it.id}
        val monday=today.minusDays((today.dayOfWeek.value-1).toLong())
        val days=(0 until today.dayOfWeek.value).map{monday.plusDays(it.toLong())}
        val work=shifts.filter{it.projectId==projectId}.distinctBy{it.id}.groupBy{it.date}
        val hours=days.map{day->day to work[day.toString()].orEmpty().sumOf{(WorkTime.minutes(it) ?: 0).toLong()}}
        val finances=entries.filter{it.projectId==projectId && FinanceMath.valid(it)}.distinctBy{it.id}.groupBy{it.currency}.mapValues{(_,rows)->
            fun sum(values:List<FinancialEntry>)=values.fold(BigDecimal.ZERO){acc,e->acc+requireNotNull(FinanceMath.money(e.net,e.currency))}
            val expenses=rows.filter{it.direction=="expense"}
            val byDate=expenses.groupBy{it.date}
            Finance(sum(rows.filter{it.direction=="income"}),sum(expenses),
                EstimateMath.categories.map{category->sum(expenses.filter{it.category==category})},
                days.map{day->day to sum(byDate[day.toString()].orEmpty())})
        }.toSortedMap()
        return Result(TaskRules.statuses.map{status->projectTasks.count{it.status==status}},projectTasks.count{TaskRules.overdue(it,today)},hours,finances)
    }
    private val netLabels=mapOf(
        "en" to "Excl. VAT","fi" to "Ilman ALV:tä","sv" to "Exkl. moms","nb" to "Ekskl. mva.","da" to "Ekskl. moms",
        "et" to "Ilma käibemaksuta","lv" to "Bez PVN","lt" to "Be PVM","ru" to "Без НДС","fr" to "Hors TVA",
        "es" to "Sin IVA","it" to "IVA esclusa","de" to "Ohne MwSt.","pl" to "Bez VAT","pt" to "Sem IVA",
        "cs" to "Bez DPH","ro" to "Fără TVA","hu" to "Áfa nélkül","el" to "Χωρίς ΦΠΑ","sk" to "Bez DPH",
        "bg" to "Без ДДС","hr" to "Bez PDV-a","sl" to "Brez DDV","uk" to "Без ПДВ","is" to "Án VSK")
    fun netLabel(language:String)=netLabels[language] ?: netLabels.getValue("en")
    fun labelsComplete()=netLabels.keys==Labels.names.keys
}
