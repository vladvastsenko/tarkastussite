package fi.vladi.tarkastussite

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupEncryptionDeviceTest {
    @Test fun nonAsciiPasswordRoundTrip(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"crypt-device-").toFile()
        val password="Тест äö Ελληνικά 123".toCharArray()
        try{
            val input=File(dir,"source").apply{writeBytes(ByteArray(1024*1024+15){it.toByte()})}
            val encrypted=File(dir,"encrypted")
            val output=File(dir,"restored")
            BackupEncryption.encrypt(input,encrypted,password)
            assertTrue(BackupEncryption.isEncrypted(encrypted))
            BackupEncryption.decrypt(encrypted,output,password)
            assertArrayEquals(input.readBytes(),output.readBytes())
        }finally{password.fill(' ');dir.deleteRecursively()}
    }
}
