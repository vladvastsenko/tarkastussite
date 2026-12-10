package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.WorkShift
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Persist transitions, not ticks. Monotonic time within a boot; wall time across reboots. */
internal data class ShiftTimer(
    val id:String,val workerId:String,val projectId:String,val startWall:Long,val zone:String,
    val anchorWall:Long,val anchorElapsed:Long,val boot:Int,val accumulated:Long=0,
    val breakMs:Long=0,val paused:Boolean=false,val stopped:Boolean=false,val areaId:String?=null
){
    fun valid():Boolean=runCatching{
        UUID.fromString(id);ZoneId.of(zone)
        require(workerId.isNotBlank() && projectId.isNotBlank() && workerId.length<=200 && projectId.length<=200)
        require(areaId==null || (areaId.isNotBlank() && areaId.length<=200))
        require(startWall>0 && anchorWall>0 && anchorElapsed>=0 && accumulated>=0 && breakMs in 0..accumulated)
        true
    }.getOrDefault(false)
    data class Clock(val wall:Long,val elapsed:Long,val boot:Int)
    data class Duration(val total:Long,val breaks:Long){val worked:Long get()=total-breaks}
    fun duration(now:Clock):Duration{
        if(stopped)return Duration(accumulated,breakMs)
        val delta=if(boot>=0 && boot==now.boot && now.elapsed>=anchorElapsed)now.elapsed-anchorElapsed
            else now.wall-anchorWall
        require(delta>=0)
        val total=Math.addExact(accumulated,delta)
        return Duration(total,if(paused)Math.addExact(breakMs,delta) else breakMs)
    }
    fun transition(now:Clock,pause:Boolean,stop:Boolean=false):ShiftTimer{
        require(!stopped)
        val time=duration(now)
        return copy(anchorWall=now.wall,anchorElapsed=now.elapsed,boot=now.boot,
            accumulated=time.total,breakMs=time.breaks,paused=pause,stopped=stop)
    }
    /** The existing tabular format represents local wall-clock minutes, not DST offsets. */
    fun proposal():WorkShift?=runCatching{
        require(stopped && accumulated in 60000L..86400000L)
        val tz=ZoneId.of(zone)
        val start=Instant.ofEpochMilli(startWall).atZone(tz).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
        val end=Instant.ofEpochMilli(Math.addExact(startWall,accumulated)).atZone(tz).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
        val days=ChronoUnit.DAYS.between(start.toLocalDate(),end.toLocalDate())
        require(days in 0L..1L)
        val elapsedMinutes=accumulated/60000L
        val localMinutes=ChronoUnit.MINUTES.between(start,end)
        require(kotlin.math.abs(localMinutes-elapsedMinutes)<=1)
        val v=WorkShift(id=id,workerId=workerId,projectId=projectId,date=start.toLocalDate().toString(),
            startMinute=start.hour*60+start.minute,endMinute=end.hour*60+end.minute,overnight=days==1L,
            breakMinutes=(breakMs/60000L).toInt())
        require(WorkTime.minutes(v)!=null);v
    }.getOrNull()
    companion object{
        fun start(workerId:String,projectId:String,now:Clock,zone:ZoneId,areaId:String?=null)=ShiftTimer(
            UUID.randomUUID().toString(),workerId,projectId,now.wall,zone.id,now.wall,now.elapsed,now.boot,areaId=areaId)
            .also{require(it.valid())}
    }
}
