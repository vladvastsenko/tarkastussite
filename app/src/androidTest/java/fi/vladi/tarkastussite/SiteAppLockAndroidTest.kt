package fi.vladi.tarkastussite

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteAppLockAndroidTest {
    @Test fun optingInCreatesAGatedEntryPointEvenAfterRecreation() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=ctx.getSharedPreferences("site_settings", Context.MODE_PRIVATE)
        val old=prefs.all[SiteBiometric.PREFERENCE] as? Boolean
        try {
            assertTrue(prefs.edit().putBoolean(SiteBiometric.PREFERENCE,true).commit())
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { assertNotNull(it.window.decorView.findViewWithTag<android.view.View>(SiteBiometric.LOCK_HEADING_TAG)) }
                scenario.recreate()
                scenario.onActivity { assertNotNull(it.window.decorView.findViewWithTag<android.view.View>(SiteBiometric.LOCK_HEADING_TAG)) }
            }
        } finally {
            val edit=prefs.edit()
            if(old==null)edit.remove(SiteBiometric.PREFERENCE) else edit.putBoolean(SiteBiometric.PREFERENCE,old)
            assertTrue(edit.commit())
        }
    }
}
