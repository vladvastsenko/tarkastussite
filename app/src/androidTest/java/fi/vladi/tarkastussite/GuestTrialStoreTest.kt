package fi.vladi.tarkastussite

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GuestTrialStoreTest {
    @Test fun trialPersistsButNeverTouchesProjectSettingsAndCanBeDismissedAfterExpiry() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("site_guest_trial", Context.MODE_PRIVATE)
        val projectPrefs = context.getSharedPreferences("site_settings", Context.MODE_PRIVATE)
        val before = projectPrefs.all
        prefs.edit().clear().commit()
        try {
            val store = GuestTrialStore(context)
            assertNull(store.current())
            assertTrue(store.start())
            val recreated = GuestTrialStore(context)
            assertTrue(requireNotNull(recreated.current()).remaining in 1..GuestTrial.DURATION)
            assertFalse(recreated.start())
            assertFalse(recreated.dismiss())
            assertTrue(prefs.edit().putLong("remaining", 0).commit())
            assertTrue(recreated.dismiss())
            assertTrue(requireNotNull(GuestTrialStore(context).current()).dismissed)
            assertFalse(recreated.start())
            assertEquals(before, projectPrefs.all)
        } finally {
            prefs.edit().clear().commit()
        }
    }
}
