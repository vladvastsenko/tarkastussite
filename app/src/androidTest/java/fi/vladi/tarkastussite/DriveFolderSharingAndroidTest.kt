package fi.vladi.tarkastussite

import android.content.Intent
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DriveFolderSharingAndroidTest {
    @Test fun opensDriveHomeWithoutExportingSafGrantOrPrivateData() {
        val chooser = DriveFolderSharing.chooser()
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val target = if (Build.VERSION.SDK_INT >= 33) chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            else chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(target)
        assertEquals(Intent.ACTION_VIEW, target!!.action)
        assertEquals("https://drive.google.com/drive/my-drive", target.dataString)
        assertNull(target.clipData)
        assertNull(target.extras)
        assertEquals(0, target.flags)
    }
}
