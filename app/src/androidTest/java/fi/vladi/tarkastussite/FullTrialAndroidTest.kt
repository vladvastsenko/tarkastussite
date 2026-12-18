package fi.vladi.tarkastussite

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Button
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FullTrialAndroidTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val context = runner.targetContext
    private fun View.allViews(): Sequence<View> = sequence {
        yield(this@allViews)
        if (this@allViews is ViewGroup) {
            for (i in 0 until childCount) yieldAll(getChildAt(i).allViews())
        }
    }

    private fun waitFor(find: () -> View?): View {
        val deadline = SystemClock.elapsedRealtime() + 20000L
        while (SystemClock.elapsedRealtime() < deadline) {
            var view: View? = null
            runner.runOnMainSync { view = find() }
            view?.let { return it }
            SystemClock.sleep(70)
        }
        throw AssertionError("Expected trial UI control did not appear")
    }

    @Test fun startFromPremiumOpensSharedDriveAndPrivateBackupSettings() {
        assumeTrue(BuildConfig.SITE_TRIAL_UI_TEST)
        assertFalse(BuildConfig.SITE_CHECKOUT)
        assertFalse(BuildConfig.SITE_ADS_ENABLED)
        val trial = context.getSharedPreferences("site_guest_trial", Context.MODE_PRIVATE)
        val prefs = context.getSharedPreferences("site_settings", Context.MODE_PRIVATE)
        val guide = context.getSharedPreferences(SiteGuidePreference.PREFS, Context.MODE_PRIVATE)
        var activity: Activity? = null
        try {
            check(trial.edit().clear().commit())
            check(prefs.edit().putString("ui_language", "en").putBoolean("onboarding_complete", true)
                .remove(SiteBiometric.PREFERENCE).commit())
            check(guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW, true).commit())
            val home = runner.startActivitySync(Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            activity = home
            fun clickable(text: String): View? = home.window.decorView.allViews().firstOrNull {
                it.isShown && it.isClickable && (it.contentDescription == text || (it as? TextView)?.text == text)
            }
            fun tap(view: View) = runner.runOnMainSync { assertTrue(view.performClick()) }
            tap(waitFor { clickable(Labels.text("en", 3)) })
            val shared = SiteSharedPdfLabels.choose("en")
            runner.runOnMainSync { assertNull(clickable(shared)) }
            fun assertNormalPremiumIcon() {
                val row=waitFor { clickable("Premium") } as Button
                runner.runOnMainSync {
                    assertEquals(SiteSuiteStyle.ACCENT, row.compoundDrawableTintList?.defaultColor)
                }
            }
            assertNormalPremiumIcon()
            tap(waitFor { clickable("Premium") })
            tap(waitFor { clickable(GuestTrialLabels.get("en").start) })
            assertTrue(GuestTrial.active(GuestTrialStore(context).current()))
            tap(waitFor { clickable("‹ " + Labels.text("en", 3)) })
            assertNormalPremiumIcon()
            waitFor { clickable(shared) }
            waitFor { clickable(Labels.text("en", 263)) }
            waitFor { clickable(DriveWorkspaceLabels.get("en").chooseFolder) }
        } finally {
            activity?.let { runner.runOnMainSync { it.finish() } }
            trial.edit().clear().commit()
        }
    }
}
