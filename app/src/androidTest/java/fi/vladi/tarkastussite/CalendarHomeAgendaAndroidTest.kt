package fi.vladi.tarkastussite

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.Project
import fi.vladi.tarkastussite.data.SiteDatabase
import fi.vladi.tarkastussite.data.SiteTask
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class CalendarHomeAgendaAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun View.descendants(): Sequence<View> = sequence {
        yield(this@descendants)
        if (this@descendants is ViewGroup) {
            for (i in 0 until childCount) yieldAll(getChildAt(i).descendants())
        }
    }

    private fun waitUntil(message: String, check: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 15_000
        while (SystemClock.elapsedRealtime() < deadline) {
            if (check()) return
            SystemClock.sleep(60)
        }
        fail(message)
    }

    @Test fun aSixWeekMonthFitsAllSevenColumnsInANarrowHomePanel() {
        val prefs = context.getSharedPreferences("site_settings", Context.MODE_PRIVATE)
        val guide = context.getSharedPreferences(SiteGuidePreference.PREFS, Context.MODE_PRIVATE)
        val previous = prefs.all
        val oldGuide = guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        var activity: Activity? = null
        try {
            check(prefs.edit().putString("ui_language", "en").putBoolean("onboarding_complete", true)
                .remove(SiteBiometric.PREFERENCE).commit())
            check(guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW, true).commit())
            val home = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("calendar_day", "2026-08-31"))
            activity = home
            val density = home.resources.displayMetrics.density
            val constrainedWidth = (285 * density).toInt()
            lateinit var panel: ViewGroup
            lateinit var grid: ViewGroup
            waitUntil("Home Calendar must render August 2026") {
                var ready = false
                instrumentation.runOnMainSync {
                    val rendered = home.window.decorView.findViewWithTag<ViewGroup>("site-home-calendar")
                    val renderedGrid = rendered?.findViewWithTag<ViewGroup>("site-home-calendar-grid")
                    if (rendered != null && renderedGrid != null && renderedGrid.width > 0) {
                        panel = rendered
                        grid = renderedGrid
                        ready = true
                    }
                }
                ready
            }
            instrumentation.runOnMainSync {
                panel.layoutParams = panel.layoutParams.apply { width = constrainedWidth }
            }
            waitUntil("The 285dp panel and its grid must finish relayout") {
                var ready = false
                instrumentation.runOnMainSync {
                    ready = panel.width == constrainedWidth &&
                        grid.width == panel.width - panel.paddingLeft - panel.paddingRight
                }
                ready
            }
            instrumentation.runOnMainSync {
                assertSame("The grid must be directly visible, not in a horizontal scroller", panel, grid.parent)
                assertEquals("Weekday labels and six weeks", 7, grid.childCount)
                val dates = mutableListOf<Int>()
                for (i in 0 until grid.childCount) {
                    val row = grid.getChildAt(i) as ViewGroup
                    assertEquals(7, row.childCount)
                    var lastRight = 0
                    for (j in 0 until 7) {
                        val cell = row.getChildAt(j)
                        assertTrue("Column ${j + 1} must fit inside the viewport", cell.left >= lastRight &&
                            cell.right <= grid.width && cell.width > 0)
                        lastRight = cell.right
                        if (i > 0 && cell is TextView) {
                            dates += cell.text.toString().toInt()
                            assertTrue("Date must retain its minimum touch height",
                                cell.height >= (47 * density).toInt())
                        }
                    }
                }
                assertEquals((1..31).toList(), dates)
            }
        } finally {
            activity?.let { home -> instrumentation.runOnMainSync { home.finish() } }
            prefs.edit().apply {
                for (key in listOf("ui_language", "onboarding_complete", SiteBiometric.PREFERENCE)) {
                    when (val value = previous[key]) {
                        is String -> putString(key, value)
                        is Boolean -> putBoolean(key, value)
                        else -> remove(key)
                    }
                }
            }.commit()
            guide.edit().apply {
                if (oldGuide == null) remove(SiteGuidePreference.DONT_SHOW)
                else putBoolean(SiteGuidePreference.DONT_SHOW, oldGuide)
            }.commit()
        }
    }

    @Test fun onlyDirectEntriesDatedTodayAppearAboveCalendar() {
        val today = LocalDate.now()
        val manual = CalendarEvent(title = "Home agenda manual today", date = today, time = LocalTime.of(9, 15))
        val future = CalendarEvent(title = "Home agenda manual tomorrow", date = today.plusDays(1), time = LocalTime.of(10, 0))
        val db = SiteDatabase.get(context)
        val dao = db.dao()
        val client = Client(name = "Home agenda fixture client")
        val project = Project(clientId = client.id, name = "Home agenda fixture project")
        val linked = SiteTask(projectId = project.id, title = "Home agenda linked deadline",
            startDate = today.minusDays(1).toString(), endDate = today.toString())
        val previousCount = db.runInTransaction(java.util.concurrent.Callable {
            CalendarLinks.collect(dao.tasks(), dao.purchases(), dao.deliveries(), dao.safetyRounds(),
                dao.safetyFindings(), dao.handovers(), dao.handoverDefects(), dao.warranties(), dao.warrantyEvents())
                .count { it.date == today }
        }) + SiteCalendar.read(context).count { it.linkKey == null && it.date == today }

        val prefs = context.getSharedPreferences("site_settings", Context.MODE_PRIVATE)
        val guide = context.getSharedPreferences(SiteGuidePreference.PREFS, Context.MODE_PRIVATE)
        val previous = prefs.all
        val oldGuide = guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        var activity: Activity? = null
        try {
            check(prefs.edit().putString("ui_language", "en").putBoolean("onboarding_complete", true)
                .remove(SiteBiometric.PREFERENCE).commit())
            check(guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW, true).commit())
            db.runInTransaction(Runnable {
                dao.insertClient(client)
                dao.insertProject(project)
                dao.insertTask(linked)
            })
            SiteCalendar.save(context, manual)
            SiteCalendar.save(context, future)
            val home = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            activity = home
            val cellDescription = today.toString() + " · " + Labels.text("en", 347) + " " + (previousCount + 2)
            fun dayCell() = home.window.decorView.descendants().firstOrNull {
                it.isShown && it.isClickable && it.contentDescription == cellDescription
            }
            waitUntil("Today's date cell must count both the manual event and the linked deadline") {
                var ready = false
                instrumentation.runOnMainSync { ready = dayCell() != null }
                ready
            }
            instrumentation.runOnMainSync {
                val title = home.window.decorView.descendants().filterIsInstance<TextView>().first {
                    it.isShown && it.text == Labels.text("en", 345)
                }
                val panel = title.parent as ViewGroup
                val texts = panel.descendants().filterIsInstance<TextView>().map { it.text.toString() }.toList()
                assertTrue(texts.any { it.contains("09:15 · " + manual.title) })
                assertFalse(texts.any { it.contains(future.title) })
                assertFalse(texts.any { it.contains(linked.title) })
                val occupied = checkNotNull(dayCell()) as TextView
                val blank = panel.descendants().filterIsInstance<TextView>().first { candidate ->
                    candidate.isClickable && candidate.compoundDrawables[3] is GradientDrawable &&
                        runCatching { LocalDate.parse(candidate.contentDescription) }.isSuccess
                }
                val occupiedDot = occupied.compoundDrawables[3] as GradientDrawable
                val blankDot = blank.compoundDrawables[3] as GradientDrawable
                assertEquals(today.dayOfMonth.toString(), occupied.text.toString())
                assertNotEquals(Color.TRANSPARENT, occupiedDot.color?.defaultColor)
                assertEquals(Color.TRANSPARENT, blankDot.color?.defaultColor)
                assertEquals(occupiedDot.bounds.height(), blankDot.bounds.height())
                assertEquals(occupied.height, blank.height)
                assertTrue(occupied.height > 0)
                assertTrue(occupied.performClick())
            }
            waitUntil("Today's calendar detail must still list both entries") {
                val root = instrumentation.uiAutomation.rootInActiveWindow
                listOf(manual.title, linked.title).all { title ->
                    root?.findAccessibilityNodeInfosByText(title).orEmpty().any { it.isVisibleToUser }
                }
            }
        } finally {
            activity?.let { home -> instrumentation.runOnMainSync { home.finish() } }
            SiteCalendar.delete(context, manual.id)
            SiteCalendar.delete(context, future.id)
            db.runInTransaction(Runnable {
                val writable = db.openHelper.writableDatabase
                writable.execSQL("DELETE FROM site_tasks WHERE id=?", arrayOf(linked.id))
                writable.execSQL("DELETE FROM projects WHERE id=?", arrayOf(project.id))
                writable.execSQL("DELETE FROM clients WHERE id=?", arrayOf(client.id))
            })
            prefs.edit().apply {
                for (key in listOf("ui_language", "onboarding_complete", SiteBiometric.PREFERENCE)) {
                    when (val value = previous[key]) {
                        is String -> putString(key, value)
                        is Boolean -> putBoolean(key, value)
                        else -> remove(key)
                    }
                }
            }.commit()
            guide.edit().apply {
                if (oldGuide == null) remove(SiteGuidePreference.DONT_SHOW)
                else putBoolean(SiteGuidePreference.DONT_SHOW, oldGuide)
            }.commit()
        }
    }
}
