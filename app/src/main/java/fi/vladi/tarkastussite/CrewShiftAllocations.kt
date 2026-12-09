package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.ShiftTaskTime

/** Preserve the recorded shift total while rounding exact millisecond task portions to minutes. */
internal fun crewShiftAllocations(proposal:CrewShiftProposal):List<ShiftTaskTime> {
    val total=requireNotNull(WorkTime.minutes(proposal.shift))
    require(proposal.portions.isNotEmpty() && proposal.portions.all{it.workedMs in 1..86_400_000L})
    val worked=proposal.portions.sumOf{it.workedMs}
    require(worked in 1..86_400_000L)
    val products=proposal.portions.map{it.workedMs*total}
    val minutes=products.map{(it/worked).toInt()}.toIntArray()
    val remainder=total-minutes.sum()
    products.indices.sortedByDescending{products[it]%worked}.take(remainder).forEach{minutes[it]++}
    return buildList{
        for((i,portion) in proposal.portions.withIndex()){
            if(minutes[i]>0)add(ShiftTaskTime(proposal.shift.id,size,portion.task?.id,portion.task?.title.orEmpty(),minutes[i]))
        }
    }
}
