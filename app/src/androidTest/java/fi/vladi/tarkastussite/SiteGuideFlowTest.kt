package fi.vladi.tarkastussite

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteGuideFlowTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun offlineBundleCoversEveryActiveLanguageAndShowsCurrentDriveAndZipLabels() {
        for (locale in Labels.names.keys) {
            val manual = checkNotNull(SiteGuide.load(context, locale))
            assertEquals(13, manual.chapters.size)
            assertTrue(manual.title.isNotBlank())
            assertTrue(manual.intro.length > 30)
            assertTrue(manual.chapters.all { it.heading.isNotBlank() && it.paragraphs.all(String::isNotBlank) })
            val drive = manual.chapters.single { it.id == "drive" }.paragraphs.joinToString()
            assertFalse("$locale: obsolete publication route",CommonDrivePdf.publishLabel(locale) in drive)
            assertTrue("$locale: choose route missing",SiteSharedPdfLabels.choose(locale) in drive)
            assertTrue("$locale: open route missing",CommonDrivePdf.openLabel(locale) in drive)
            assertTrue("$locale: explicit save route missing", "${Labels.text(locale, 40)} → ${SitePdfDestination.labels(locale).shared}" in drive)
            assertTrue("$locale: PDF-only scope missing",SiteSharedPdfLabels.hint(locale) in drive)
            assertFalse("$locale: obsolete project transfer in manual",DriveWorkspaceLabels.get(locale).scope in drive)
            val backup = manual.chapters.single { it.id == "backup" }.paragraphs
            val backupPath = "${Labels.text(locale, 3)} → ${SiteBackupLabels.title(locale)}"
            assertEquals("$backupPath → ${Labels.text(locale, 263)} (Premium)", backup[0])
            assertEquals("$backupPath → ${Labels.text(locale, 264)} (Premium)", backup[2])
            val time = manual.chapters.single { it.id == "time" }.paragraphs
            assertTrue("$locale: direct manual entry missing", time.first().contains(Labels.text(locale, 327)))
            assertTrue("$locale: crew timer path missing", time.first().contains(CrewTimerLabels.get(locale).title))
        }
        assertEquals(Labels.names.keys, SiteBackupLabels.languages)
        assertEquals(Labels.names.keys, SiteSharedPdfLabels.languages)
        assertEquals("Личные резервные копии", SiteBackupLabels.title("ru"))
        assertEquals("Руководство пользователя", SiteGuide.load(context, "ru")?.title)
        assertEquals(SiteGuide.load(context, "en"), SiteGuide.load(context, "../unknown"))
    }

    @Test fun firstHomeReminderOpensLocalManualAndRememberedOptOutKeepsSettingsEntry() {
        val prefs = context.getSharedPreferences("site_settings", Context.MODE_PRIVATE)
        val reminder = context.getSharedPreferences(SiteGuidePreference.PREFS, Context.MODE_PRIVATE)
        val previousLanguage = prefs.getString("ui_language", null)
        val previousOnboarding = prefs.all["onboarding_complete"] as? Boolean
        val previousLegacy = prefs.all["skip_welcome"] as? Boolean
        val previousSuppressed = reminder.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        prefs.edit().putString("ui_language", "en").remove("onboarding_complete").remove("skip_welcome").commit()
        reminder.edit().remove(SiteGuidePreference.DONT_SHOW).commit()
        var activity: MainActivity? = null
        try {
            activity = launch()
            val continueButton = awaitNode("Continue")
            val artNode = awaitNode("Tarkastus Site", byDescription = true)
            val artBounds = Rect().also(artNode::getBoundsInScreen)
            val buttonBounds = Rect().also(continueButton::getBoundsInScreen)
            assertFalse("Welcome controls must not cover the artwork", Rect.intersects(artBounds, buttonBounds))
            val welcome = checkNotNull(activity)
            instrumentation.runOnMainSync {
                fun findArt(view: View): ImageView? {
                    if (view is ImageView && view.contentDescription == "Tarkastus Site") return view
                    if (view is ViewGroup) for (index in 0 until view.childCount) findArt(view.getChildAt(index))?.let { return it }
                    return null
                }
                val art = checkNotNull(findArt(welcome.window.decorView)).drawable
                assertEquals(941, art.intrinsicWidth)
                assertEquals(1672, art.intrinsicHeight)
            }
            assertTrue(context.packageManager.getApplicationIcon(context.packageName) is AdaptiveIconDrawable)
            assertTrue(context.getDrawable(R.mipmap.site_launcher_round) is AdaptiveIconDrawable)
            assertNull(findNode("Don't show again"))
            click("Continue")
            awaitNode("Please read the user guide")
            val checkbox = awaitNode("Don't show again")
            assertTrue(checkbox.isCheckable)
            assertFalse(checkbox.isChecked)
            click("Don't show again")
            click("Open user guide")
            awaitNode("User guide")
            click("1. " + checkNotNull(SiteGuide.load(context, "en")).chapters.first().heading)
            awaitNode(checkNotNull(SiteGuide.load(context, "en")).chapters.first().paragraphs.first())
            instrumentation.runOnMainSync { activity?.finish() }
            activity = null

            activity = launch()
            awaitNode("Settings", byDescription = true)
            assertTrue(SiteGuidePreference.isSuppressed(context))
            assertNull(findNode("Don't show again"))
            click("Settings", byDescription = true)
            click("Open user guide")
            awaitNode("User guide")
        } finally {
            instrumentation.runOnMainSync { activity?.finish() }
            prefs.edit().apply {
                if (previousLanguage == null) remove("ui_language") else putString("ui_language", previousLanguage)
                if (previousOnboarding == null) remove("onboarding_complete") else putBoolean("onboarding_complete", previousOnboarding)
                if (previousLegacy == null) remove("skip_welcome") else putBoolean("skip_welcome", previousLegacy)
            }.commit()
            reminder.edit().apply {
                if (previousSuppressed == null) remove(SiteGuidePreference.DONT_SHOW)
                else putBoolean(SiteGuidePreference.DONT_SHOW, previousSuppressed)
            }.commit()
        }
    }

    private fun launch() = instrumentation.startActivitySync(
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    ) as MainActivity

    private fun findNode(name: String, byDescription: Boolean = false): AccessibilityNodeInfo? {
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            node ?: return null
            val key = if (byDescription) node.contentDescription else node.text
            if (node.isVisibleToUser && key?.toString()?.equals(name, ignoreCase = true) == true) return node
            for (index in 0 until node.childCount) find(node.getChild(index))?.let { return it }
            return null
        }
        return find(instrumentation.uiAutomation.rootInActiveWindow)
    }

    private fun awaitNode(name: String, byDescription: Boolean = false): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 15_000
        while (SystemClock.elapsedRealtime() < deadline) {
            findNode(name, byDescription)?.let { return it }
            SystemClock.sleep(100)
        }
        throw AssertionError("Missing visible accessibility node: $name")
    }

    private fun click(name: String, byDescription: Boolean = false) {
        val node = awaitNode(name, byDescription)
        assertTrue("Click failed: $name", node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }
}
