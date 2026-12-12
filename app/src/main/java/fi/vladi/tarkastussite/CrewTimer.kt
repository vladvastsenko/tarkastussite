package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.WorkShift
import java.time.Instant
import java.time.ZoneId

/** An immutable label snapshot; deleting or renaming a task does not rewrite recorded time. */
internal data class CrewTask(val id:String,val title:String){
    init { require(id.isNotBlank() && id.length<=200 && title.isNotBlank() && title.length<=1000) }
}

internal data class CrewWorkPortion(val task:CrewTask?,val workedMs:Long){
    init { require(workedMs>0) }
}

internal data class CrewShiftProposal(val shift:WorkShift,val portions:List<CrewWorkPortion>)

/** Closed allocations contain exact working time, not elapsed time including breaks. */
internal data class CrewMember(
    val timer:ShiftTimer,
    val task:CrewTask?,
    val portions:List<CrewWorkPortion> = emptyList(),
){
    private val allocated:Long=portions.fold(0L){total,p->Math.addExact(total,p.workedMs)}
    init {
        require(timer.valid() && !(timer.stopped && timer.paused) && portions.size<=MAX_PORTIONS)
        require(allocated<=timer.accumulated-timer.breakMs)
    }

    /** Anchor the existing clock before splitting; switching while paused never logs a break as work. */
    fun withTask(next:CrewTask?,now:ShiftTimer.Clock):CrewMember {
        require(!timer.stopped)
        if(task?.id==next?.id)return this
        val anchored=timer.transition(now,pause=timer.paused)
        if(anchored.autoStopped)return copy(timer=anchored)
        val newWork=anchored.accumulated-anchored.breakMs-allocated
        val closed=if(newWork==0L)portions else portions+CrewWorkPortion(task,newWork)
        return copy(timer=anchored,task=next,portions=closed)
    }

    fun proposal():CrewShiftProposal? {
        val shift=timer.proposal() ?: return null
        val worked=timer.accumulated-timer.breakMs
        if(worked<=0L)return null
        val remaining=worked-allocated
        val recordedAt=Instant.ofEpochMilli(timer.anchorWall).toString()
        val recorded=shift.copy(createdAt=recordedAt,modifiedAt=recordedAt)
        return CrewShiftProposal(recorded,if(remaining==0L)portions else portions+CrewWorkPortion(task,remaining))
    }

    companion object {
        const val MAX_PORTIONS=256
    }
}

/**
 * Each person has an independent timer and can be on a different task.
 * A stopped entry is still pending until its matching shift safely reaches the database.
 */
internal data class CrewTimer(val members:List<CrewMember> = emptyList()){
    init {
        require(members.size<=MAX_WORKERS)
        require(members.map{it.timer.workerId}.toSet().size==members.size)
        require(members.map{it.timer.id}.toSet().size==members.size)
    }

    fun start(workerIds:List<String>,projectId:String,task:CrewTask?,now:ShiftTimer.Clock,zone:ZoneId,areaId:String?=null):CrewTimer {
        val requested=workerIds.toSet()
        require(requested.isNotEmpty() && requested.size==workerIds.size)
        require(workerIds.size<=MAX_WORKERS-members.size)
        require(members.none{it.timer.workerId in requested})
        return copy(members=members+workerIds.map{CrewMember(ShiftTimer.start(it,projectId,now,zone,areaId),task)})
    }

    private fun change(workerId:String,action:(CrewMember)->CrewMember):CrewTimer {
        val index=members.indexOfFirst{it.timer.workerId==workerId}
        require(index>=0)
        val next=members.toMutableList()
        next[index]=action(next[index])
        return copy(members=next.toList())
    }

    fun pause(workerId:String,now:ShiftTimer.Clock)=change(workerId){m->
        require(!m.timer.paused)
        m.copy(timer=m.timer.transition(now,pause=true))
    }

    fun resume(workerId:String,now:ShiftTimer.Clock)=change(workerId){m->
        require(m.timer.paused)
        m.copy(timer=m.timer.transition(now,pause=false))
    }

    fun stop(workerId:String,now:ShiftTimer.Clock)=change(workerId){m->
        m.copy(timer=m.timer.transition(now,pause=false,stop=true))
    }

    fun switchTask(workerId:String,task:CrewTask?,now:ShiftTimer.Clock)=change(workerId){it.withTask(task,now)}

    fun stopAll(now:ShiftTimer.Clock):CrewTimer=copy(members=members.map{
        if(it.timer.stopped)it else it.copy(timer=it.timer.transition(now,pause=false,stop=true))
    })

    fun clearSaved(workerId:String,shiftId:String):CrewTimer=copy(members=members.filterNot{
        it.timer.stopped && it.timer.workerId==workerId && it.timer.id==shiftId
    })

    companion object {
        const val MAX_WORKERS=250
    }
}
