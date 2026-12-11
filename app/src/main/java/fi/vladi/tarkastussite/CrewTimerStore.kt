package fi.vladi.tarkastussite

import android.content.Context
import kotlinx.serialization.json.*

/** Versioned, bounded codec. Invalid state fails closed so an unreadable shift is never discarded on start. */
internal object CrewTimerCodec {
    private const val VERSION=1
    private const val MAX_BYTES=1024*1024
    // Keep room for larger timestamp/elapsed values during stop/pause/resume of a full crew.
    private const val TRANSITION_RESERVE=64*1024
    private fun JsonObject.string(key:String)=getValue(key).jsonPrimitive.also{require(it.isString)}.content
    private fun JsonObject.scalar(key:String)=getValue(key).jsonPrimitive.also{require(!it.isString)}

    private fun task(value:CrewTask?):JsonElement=value?.let {
        buildJsonObject { put("id",it.id);put("title",it.title) }
    } ?: JsonNull

    private fun readTask(value:JsonElement):CrewTask?=if(value==JsonNull)null else value.jsonObject.let{
        CrewTask(it.string("id"),it.string("title"))
    }

    private fun encodeTimer(value:ShiftTimer)=buildJsonObject{
        put("id",value.id);put("worker",value.workerId);put("project",value.projectId)
        put("start",value.startWall);put("zone",value.zone);put("wall",value.anchorWall)
        put("elapsed",value.anchorElapsed);put("boot",value.boot);put("total",value.accumulated)
        put("break",value.breakMs);put("paused",value.paused);put("stopped",value.stopped)
        if(value.autoStopped)put("autoStopped",true)
        value.areaId?.let{put("area",it)}
    }

    private fun readTimer(value:JsonObject):ShiftTimer=with(value){
        ShiftTimer(string("id"),string("worker"),string("project"),scalar("start").long,
            string("zone"),scalar("wall").long,scalar("elapsed").long,scalar("boot").int,
            scalar("total").long,scalar("break").long,scalar("paused").boolean,scalar("stopped").boolean,if("area" in value)string("area") else null,
            if("autoStopped" in value)scalar("autoStopped").boolean else false)
    }

    fun encode(value:CrewTimer,reserve:Boolean=false):String=buildJsonObject{
        put("v",VERSION)
        put("members",buildJsonArray{
            value.members.forEach{member->
                add(buildJsonObject{
                    put("timer",encodeTimer(member.timer));put("task",task(member.task))
                    put("portions",buildJsonArray{
                        member.portions.forEach{portion->
                            add(buildJsonObject{put("task",task(portion.task));put("worked",portion.workedMs)})
                        }
                    })
                })
            }
        })
    }.toString().also{
        val limit=if(reserve) MAX_BYTES-TRANSITION_RESERVE else MAX_BYTES
        require(it.length<=limit && it.toByteArray(Charsets.UTF_8).size<=limit)
    }

    fun decode(raw:String):CrewTimer {
        require(raw.length<=MAX_BYTES && raw.toByteArray(Charsets.UTF_8).size<=MAX_BYTES)
        val value=Json.parseToJsonElement(raw).jsonObject
        require(value.scalar("v").int==VERSION)
        val members=value.getValue("members").jsonArray
        require(members.size<=CrewTimer.MAX_WORKERS)
        return CrewTimer(members.map{it.jsonObject.let{member->
            val portions=member.getValue("portions").jsonArray
            require(portions.size<=CrewMember.MAX_PORTIONS)
            CrewMember(readTimer(member.getValue("timer").jsonObject),readTask(member.getValue("task")),
                portions.map{p->p.jsonObject.let{portion->
                    CrewWorkPortion(readTask(portion.getValue("task")),portion.scalar("worked").long)
                }})
        }})
    }
}

internal object CrewTimerStore {
    private const val PREFS="site_crew_timer"
    private const val KEY="state"
    private fun prefs(c:Context)=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE)

    @Synchronized fun read(c:Context):CrewTimer=
        prefs(c).getString(KEY,null)?.let(CrewTimerCodec::decode) ?: CrewTimer()

    @Synchronized fun save(c:Context,value:CrewTimer,expected:CrewTimer){
        require(read(c)==expected)
        if(value==expected)return
        val edit=prefs(c).edit()
        if(value.members.isEmpty())edit.remove(KEY)
        else {
            val prior=expected.members.associateBy{it.timer.id}
            val expands=value.members.any{after->
                val before=prior[after.timer.id]
                before==null || before.task!=after.task || before.portions!=after.portions
            }
            edit.putString(KEY,CrewTimerCodec.encode(value,reserve=expands))
        }
        check(edit.commit())
    }
}
