package fi.vladi.tarkastussite

import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class PlayPurchaseSignatureTest {
    @Test fun matchingPlayKeyVerifiesOnlyTheSignedPayload(){
        val pair=KeyPairGenerator.getInstance("RSA").apply{initialize(2048)}.generateKeyPair()
        val key=Base64.getEncoder().encodeToString(pair.public.encoded)
        val payload="""{"packageName":"fi.vladi.tarkastussite","productId":"tarkastus_site_premium"}"""
        val signature=Signature.getInstance("SHA1withRSA").apply{initSign(pair.private);update(payload.toByteArray())}.sign()
        val encoded=Base64.getEncoder().encodeToString(signature)
        assertTrue(PlayPurchaseSignature.verify(key,payload,encoded))
        assertFalse(PlayPurchaseSignature.verify(key,payload+"modified",encoded))
        assertFalse(PlayPurchaseSignature.verify("not a key",payload,encoded))
    }
}
