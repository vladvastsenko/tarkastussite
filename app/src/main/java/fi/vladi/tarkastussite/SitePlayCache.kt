package fi.vladi.tarkastussite

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** A bounded local grace interval, not Play's expiration timestamp. */
internal data class PlayOfflineLease(val until:Long,val wall:Long,val elapsed:Long,val boot:Int,val high:Long=wall){
    fun clock(now:GuestTrial.Time):Long?{
        if(now.wall<=0 || now.elapsed<0 || now.boot<0 || boot<0 || now.boot<boot)return null
        if(now.boot==boot){
            if(now.elapsed<elapsed)return null
            return runCatching{maxOf(now.wall,Math.addExact(wall,now.elapsed-elapsed),high)}.getOrNull()
        }
        return now.wall.takeIf{it>=high}
    }
    fun valid()=wall>0 && elapsed>=0 && boot>=0 && high>=wall && until>high && until-wall<=WINDOW
    companion object{const val WINDOW=7L*24*60*60*1000}
}
internal class SitePlayCache(private val context:Context){
    private val prefs=context.getSharedPreferences("site_play_grace_v1",Context.MODE_PRIVATE)
    private var loaded=false
    private var record:PlayOfflineLease?=null
    private var persistedHigh=0L
    fun stamp()=GuestTrial.Time(System.currentTimeMillis(),SystemClock.elapsedRealtime(),
        runCatching{Settings.Global.getInt(context.contentResolver,Settings.Global.BOOT_COUNT)}.getOrDefault(-1))
    @Synchronized private fun load(){
        if(!loaded){record=read();persistedHigh=record?.high ?: 0L;loaded=true}
    }
    @Synchronized fun active():Boolean{
        load()
        val lease=record ?: return false
        val now=stamp()
        val time=lease.clock(now) ?: return false
        if(time>=lease.until){clear();return false}
        if(time>lease.high || now.boot!=lease.boot){
            val next=if(now.boot!=lease.boot)lease.copy(wall=time,elapsed=now.elapsed,boot=now.boot,high=time) else lease.copy(high=time)
            record=next
            if((now.boot!=lease.boot || time-persistedHigh>=30_000L) && write(next))persistedHigh=time
        }
        return true
    }
    @Synchronized fun verified(request:GuestTrial.Time):Boolean{
        load()
        val now=stamp()
        if(now.boot<0 || now.boot!=request.boot || now.elapsed<request.elapsed || request.wall<=0)return false
        val at=maxOf(request.wall,record?.clock(request) ?: 0L)
        val until=runCatching{Math.addExact(at,PlayOfflineLease.WINDOW)}.getOrNull() ?: return false
        val verified=PlayOfflineLease(until,at,request.elapsed,request.boot)
        if(!verified.valid())return false
        // Honor an accepted subscription in this process even when Android Keystore
        // cannot persist a new proof. Per-process state never extends a prior cache on disk.
        record=verified
        if(write(verified))persistedHigh=at
        return true
    }
    @Synchronized fun clear(){
        record=null;persistedHigh=0L;loaded=true
        prefs.edit().remove("proof").commit()
    }
    private fun sign(data:ByteArray,create:Boolean):ByteArray{
        val alias="tarkastus_site_play_hmac_v1"
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        val key=ks.getKey(alias,null) as? SecretKey ?: if(create){
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256,"AndroidKeyStore").apply{
                init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY).build())
            }.generateKey()
        }else error("Missing proof key")
        return Mac.getInstance("HmacSHA256").apply{init(key)}.doFinal(data)
    }
    private fun read():PlayOfflineLease?=runCatching{
        val parts=prefs.getString("proof",null)?.split('.') ?: return null
        require(parts.size==2 && parts[0].length<=256 && parts[1].length<=64)
        val data=Base64.decode(parts[0],Base64.NO_WRAP)
        require(MessageDigest.isEqual(Base64.decode(parts[1],Base64.NO_WRAP),sign(data,false)))
        val f=data.toString(Charsets.UTF_8).split('\n')
        require(f.size==5)
        PlayOfflineLease(f[0].toLong(),f[1].toLong(),f[2].toLong(),f[3].toInt(),f[4].toLong()).also{require(it.valid())}
    }.getOrNull()
    private fun write(lease:PlayOfflineLease):Boolean=runCatching{
        val bytes=listOf(lease.until,lease.wall,lease.elapsed,lease.boot,lease.high).joinToString("\n").toByteArray(Charsets.UTF_8)
        val data=Base64.encodeToString(bytes,Base64.NO_WRAP)
        val signature=Base64.encodeToString(sign(bytes,true),Base64.NO_WRAP)
        prefs.edit().putString("proof","$data.$signature").commit()
    }.getOrDefault(false)
}
