package fi.vladi.tarkastussite

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONObject

internal object ShiftTimerStore{
    private fun prefs(c:Context)=c.getSharedPreferences("site_shift_timer",Context.MODE_PRIVATE)
    fun clock(c:Context)=ShiftTimer.Clock(System.currentTimeMillis(),SystemClock.elapsedRealtime(),
        runCatching{Settings.Global.getInt(c.contentResolver,Settings.Global.BOOT_COUNT,-1)}.getOrDefault(-1))
    @Synchronized fun read(c:Context):ShiftTimer?=prefs(c).getString("active",null)?.let{raw->
        val o=JSONObject(raw)
        ShiftTimer(o.getString("id"),o.getString("worker"),o.getString("project"),o.getLong("start"),
            o.getString("zone"),o.getLong("wall"),o.getLong("elapsed"),o.getInt("boot"),o.getLong("total"),
            o.getLong("break"),o.getBoolean("paused"),o.getBoolean("stopped"),autoStopped=o.optBoolean("autoStopped")).also{require(it.valid())}
    }
    @Synchronized fun save(c:Context,v:ShiftTimer,expected:ShiftTimer?){
        require(v.valid() && read(c)==expected)
        val raw=JSONObject().put("id",v.id).put("worker",v.workerId).put("project",v.projectId)
            .put("start",v.startWall).put("zone",v.zone).put("wall",v.anchorWall).put("elapsed",v.anchorElapsed)
            .put("boot",v.boot).put("total",v.accumulated).put("break",v.breakMs)
            .put("paused",v.paused).put("stopped",v.stopped).put("autoStopped",v.autoStopped).toString()
        check(prefs(c).edit().putString("active",raw).commit())
    }
    @Synchronized fun clear(c:Context,id:String){
        if(read(c)?.id==id)check(prefs(c).edit().remove("active").commit())
    }
}
