package fi.vladi.tarkastussite

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

internal object PlayPurchaseSignature {
    /** Play Billing returns this signature over its original purchase JSON. The public key
     * is the app's Play Console licensing key, not the APK-signing certificate. */
    fun verify(key:String,payload:String,signature:String):Boolean=runCatching{
        val publicKey=KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(key)))
        Signature.getInstance("SHA1withRSA").apply{
            initVerify(publicKey);update(payload.toByteArray(Charsets.UTF_8))
        }.verify(Base64.getDecoder().decode(signature))
    }.getOrDefault(false)
}
