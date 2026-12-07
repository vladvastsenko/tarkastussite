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

/** Device-private, integrity-protected evidence; never stores a billing token or password. */
internal class SiteOfflinePremiumStore(private val context: Context, private val trial:Boolean=false) {
    private val prefs = context.getSharedPreferences(if(trial)"site_verified_trial_v1" else "site_verified_offline_v1", Context.MODE_PRIVATE)
    private var loaded = false
    private var cached: OfflinePremiumProof? = null
    private var persistedHighWater = 0L
    private val boot: Int get() = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)

    fun active(status: AccountStatus): Boolean {
        if (!status.signedIn || !status.verified || status.uid.isNullOrBlank()) return false
        if (!loaded) {
            cached = read()
            persistedHighWater = cached?.highWater ?: 0L
            loaded = true
        }
        val record = cached ?: return false
        val wall = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val bootCount = boot
        if (record.uid != status.uid) return false
        val now = record.time(wall, elapsed, bootCount) ?: return false
        if (now >= record.expiration) { clear(); return false }
        val newKnownBoot = bootCount >= 0 && bootCount != record.verifiedBoot
        if (now > record.highWater || newKnownBoot) {
            // Validate reboot against the prior high-water mark, then resume monotonic
            // progression on the new boot, including when the wall clock stops advancing.
            val next = if (newKnownBoot) record.copy(
                verifiedWall = now, verifiedElapsed = elapsed, verifiedBoot = bootCount, highWater = now,
            ) else record.copy(highWater = now)
            cached = next
            if ((newKnownBoot || now - persistedHighWater >= 30_000L) && write(next)) persistedHighWater = now
        }
        return true
    }

    fun verified(uid: String, expiresAt: Long, serverNow: Long) {
        val wall = System.currentTimeMillis()
        val anchor = maxOf(wall, serverNow)
        if (expiresAt <= anchor) return
        val record = OfflinePremiumProof(uid, expiresAt, anchor, SystemClock.elapsedRealtime(), boot)
        if (write(record)) {
            cached = record
            persistedHighWater = record.highWater
            loaded = true
        }
    }

    fun clear() { cached = null; loaded = true; persistedHighWater = 0L; prefs.edit().remove("proof").commit() }

    private fun key(create: Boolean): SecretKey? {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = if(trial)"tarkastus_site_verified_trial_hmac_v1" else "tarkastus_site_verified_offline_hmac_v1"
        return ks.getKey(alias, null) as? SecretKey ?: if (create) {
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY).build())
            }.generateKey()
        } else null
    }
    private fun sign(data: ByteArray, create: Boolean): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(requireNotNull(key(create))) }.doFinal(data)
    private fun base64(data: ByteArray) = Base64.encodeToString(data, Base64.NO_WRAP)
    private fun decode(data: String) = Base64.decode(data, Base64.NO_WRAP)
    private fun read(): OfflinePremiumProof? = runCatching {
        val parts = prefs.getString("proof", null)?.split('.') ?: return null
        require(parts.size == 2 && parts[0].length <= 1024 && parts[1].length <= 64)
        val data = decode(parts[0])
        require(MessageDigest.isEqual(decode(parts[1]), sign(data, false)))
        val fields = data.toString(Charsets.UTF_8).split('\n')
        require(fields.size == 6)
        OfflinePremiumProof(fields[0], fields[1].toLong(), fields[2].toLong(), fields[3].toLong(), fields[4].toInt(), fields[5].toLong())
            .also { require(it.uid.isNotBlank() && it.expiration > it.verifiedWall && it.highWater >= it.verifiedWall) }
    }.getOrNull()
    private fun write(proof: OfflinePremiumProof): Boolean = runCatching {
        val data = listOf(proof.uid, proof.expiration, proof.verifiedWall, proof.verifiedElapsed, proof.verifiedBoot, proof.highWater)
            .joinToString("\n").toByteArray(Charsets.UTF_8)
        prefs.edit().putString("proof", "${base64(data)}.${base64(sign(data, true))}").commit()
    }.getOrDefault(false)
}
