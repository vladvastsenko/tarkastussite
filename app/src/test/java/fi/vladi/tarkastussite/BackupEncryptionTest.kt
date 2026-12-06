package fi.vladi.tarkastussite

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BackupEncryptionTest {
    @Test fun roundTripAndRejectWrongPasswordTamperingTruncationAndExistingTarget(){
        val dir=kotlin.io.path.createTempDirectory("site-encryption-").toFile()
        val password="a long test password".toCharArray()
        try{
            val source=File(dir,"source.zip").apply{writeBytes(ByteArray(1024*1024+17){(it%251).toByte()})}
            val encrypted=File(dir,"encrypted")
            val restored=File(dir,"restored.zip")
            BackupEncryption.encrypt(source,encrypted,password)
            assertTrue(BackupEncryption.isEncrypted(encrypted))
            assertFalse(BackupEncryption.isEncrypted(source))
            BackupEncryption.decrypt(encrypted,restored,password)
            assertArrayEquals(source.readBytes(),restored.readBytes())
            assertTrue(runCatching{BackupEncryption.decrypt(encrypted,restored,password)}.isFailure)
            assertArrayEquals(source.readBytes(),restored.readBytes())
            val rejected=File(dir,"rejected")
            val wrong="wrong password".toCharArray()
            try{assertTrue(runCatching{BackupEncryption.decrypt(encrypted,rejected,wrong)}.isFailure)}
            finally{wrong.fill(' ')}
            assertFalse(rejected.exists())
            val bytes=encrypted.readBytes()
            val altered=File(dir,"altered").apply{writeBytes(bytes.copyOf().also{it[it.lastIndex]=(it.last().toInt() xor 1).toByte()})}
            assertTrue(runCatching{BackupEncryption.decrypt(altered,rejected,password)}.isFailure)
            assertFalse(rejected.exists())
            val truncated=File(dir,"truncated").apply{writeBytes(bytes.copyOf(bytes.size-1))}
            assertTrue(runCatching{BackupEncryption.decrypt(truncated,rejected,password)}.isFailure)
            assertFalse(rejected.exists())
            val extended=File(dir,"extended").apply{writeBytes(bytes+byteArrayOf(0))}
            assertTrue(runCatching{BackupEncryption.decrypt(extended,rejected,password)}.isFailure)
            assertFalse(rejected.exists())
            assertTrue(dir.listFiles()!!.none{it.name.startsWith("site-crypt-")})
        }finally{password.fill(' ');dir.deleteRecursively()}
    }
}
