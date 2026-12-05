package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

internal object SafetyRules {
    val methods=listOf("TR2010","MVR2017")
    val tr=listOf("work","scaffold","tools","fall","electric","order","dust")
    val mvr=listOf("machine_work","equipment","protection","traffic","storage")
    fun categories(method:String)=when(method){"TR2010"->tr;"MVR2017"->mvr;else->emptyList()}
    fun categoryKey(method:String,category:String):Int = (if(method=="TR2010") 160 else 167)+categories(method).indexOf(category).also{require(it>=0)}
    private fun date(value:String):LocalDate? =
        if(value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) runCatching { LocalDate.parse(value) }.getOrNull() else null
    fun valid(round:SafetyRound)=round.projectId.isNotBlank() && round.method in methods && date(round.date)!=null && round.participants.isNotBlank() && round.scope.isNotBlank()
    fun validCount(round:SafetyRound,value:SafetyCount)=value.roundId==round.id && value.zone.isNotBlank() &&
        value.category in categories(round.method) && value.correct in 0..1000000 && value.incorrect in 0..1000000
    fun validFinding(round:SafetyRound,value:SafetyFinding):Boolean {
        val day=date(round.date) ?: return false
        if(value.roundId!=round.id || value.category !in categories(round.method) || value.zone.isBlank() || value.description.isBlank() ||
            value.action.isBlank() || value.responsible.isBlank()) return false
        val due=value.dueDate?.let{date(it) ?: return false}
        val closed=value.closedDate?.let{date(it) ?: return false}
        if(due!=null && due.isBefore(day) || closed!=null && closed.isBefore(day)) return false
        if(value.immediateDanger && due!=day) return false
        return (closed==null)==value.closureNote.isBlank()
    }
    data class Score(val correct:Long,val incorrect:Long) {
        val percent:BigDecimal? get()=if(correct+incorrect==0L) null else BigDecimal.valueOf(correct).multiply(BigDecimal("100")).divide(BigDecimal.valueOf(correct+incorrect),1,RoundingMode.HALF_UP)
    }
    fun score(values:List<SafetyCount>)=Score(values.sumOf{it.correct.toLong()},values.sumOf{it.incorrect.toLong()})
}
