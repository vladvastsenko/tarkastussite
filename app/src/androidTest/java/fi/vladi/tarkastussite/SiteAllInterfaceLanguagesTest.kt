package fi.vladi.tarkastussite

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteAllInterfaceLanguagesTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private data class Expectation(val code: String, val name: String, val settings: String,
        val language: String, val personal: String, val firstName: String)

    // Fixed expectations, deliberately not generated from the runtime localization lookup.
    private val expectations = listOf(
        Expectation("en", "English", "Settings", "Interface language", "Personal details", "First name"),
        Expectation("fi", "Suomi", "Asetukset", "Käyttöliittymän kieli", "Henkilötiedot", "Etunimi"),
        Expectation("sv", "Svenska", "Inställningar", "Gränssnittsspråk", "Personuppgifter", "Förnamn"),
        Expectation("nb", "Norsk", "Innstillinger", "Grensesnittspråk", "Personopplysninger", "Fornavn"),
        Expectation("da", "Dansk", "Indstillinger", "Grænsefladesprog", "Personlige oplysninger", "Fornavn"),
        Expectation("et", "Eesti", "Seaded", "Kasutajaliidese keel", "Isikuandmed", "Eesnimi"),
        Expectation("lv", "Latviešu", "Iestatījumi", "Saskarnes valoda", "Personas dati", "Vārds"),
        Expectation("lt", "Lietuvių", "Nustatymai", "Sąsajos kalba", "Asmens duomenys", "Vardas"),
        Expectation("ru", "Русский", "Настройки", "Язык интерфейса", "Персональные данные", "Имя"),
        Expectation("fr", "Français", "Paramètres", "Langue de l’interface", "Informations personnelles", "Prénom"),
        Expectation("es", "Español", "Ajustes", "Idioma de la interfaz", "Datos personales", "Nombre"),
        Expectation("it", "Italiano", "Impostazioni", "Lingua dell’interfaccia", "Dati personali", "Nome"),
        Expectation("de", "Deutsch", "Einstellungen", "Oberflächensprache", "Persönliche Daten", "Vorname"),
        Expectation("pl", "Polski", "Ustawienia", "Język interfejsu", "Dane osobowe", "Imię"),
        Expectation("pt", "Português", "Definições", "Idioma da interface", "Dados pessoais", "Nome próprio"),
        Expectation("cs", "Čeština", "Nastavení", "Jazyk rozhraní", "Osobní údaje", "Jméno"),
        Expectation("ro", "Română", "Setări", "Limba interfeței", "Date personale", "Prenume"),
        Expectation("hu", "Magyar", "Beállítások", "Felület nyelve", "Személyes adatok", "Keresztnév"),
        Expectation("el", "Ελληνικά", "Ρυθμίσεις", "Γλώσσα διεπαφής", "Προσωπικά στοιχεία", "Όνομα"),
        Expectation("sk", "Slovenčina", "Nastavenia", "Jazyk rozhrania", "Osobné údaje", "Meno"),
        Expectation("bg", "Български", "Настройки", "Език на интерфейса", "Лични данни", "Име"),
        Expectation("hr", "Hrvatski", "Postavke", "Jezik sučelja", "Osobni podaci", "Ime"),
        Expectation("sl", "Slovenščina", "Nastavitve", "Jezik vmesnika", "Osebni podatki", "Ime"),
        Expectation("uk", "Українська", "Налаштування", "Мова інтерфейсу", "Персональні дані", "Ім’я"),
        Expectation("is", "Íslenska", "Stillingar", "Tungumál viðmóts", "Persónuupplýsingar", "Fornafn"),
    )

    @Test fun everyPickerLanguageRefreshesPersonalSettingsAndPersists() {
        assertEquals(25, expectations.size)
        assertEquals(expectations.map { it.code }, Labels.names.keys.toList())
        val prefs = context.getSharedPreferences("site_settings", Context.MODE_PRIVATE)
        val guide = context.getSharedPreferences(SiteGuidePreference.PREFS, Context.MODE_PRIVATE)
        val keys = listOf("ui_language", "onboarding_complete", "skip_welcome", SiteBiometric.PREFERENCE)
        val previous = prefs.all.filterKeys { it in keys }
        val suppress = guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        check(prefs.edit().putString("ui_language", "en").putBoolean("onboarding_complete", true)
            .putBoolean("skip_welcome", true).putBoolean(SiteBiometric.PREFERENCE, false).commit())
        check(guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW, true).commit())
        var activity: MainActivity? = null
        try {
            val current = instrumentation.startActivitySync(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ) as MainActivity
            activity = current
            waitFor("Settings entry point") { inspect(current) { views ->
                views.firstOrNull { it.contentDescription == "Settings" && it.isClickable }?.performClick() == true
            } }
            waitFor("personal settings") { inspect(current) { views ->
                views.filterIsInstance<TextView>().firstOrNull {
                    it.isClickable && it.text.toString() == "Configure personal information"
                }?.performClick() == true
            } }
            var before = expectations.first()
            verify(current, before)
            for (after in expectations.drop(1) + expectations.first()) {
                waitFor("open language picker for ${before.code}") { inspect(current) { views ->
                    views.filterIsInstance<TextView>().firstOrNull {
                        it.isClickable && it.text.toString() == pickerText(before)
                    }?.performClick() == true
                } }
                select(after.name, forward = after.code != "en")
                waitFor("picker stores ${after.code}") { prefs.getString("ui_language", null) == after.code }
                verify(current, after)
                Log.i("SiteLocaleCheck", "PASS ${after.code}: ${after.settings} / ${after.language} / ${after.personal}")
                before = after
            }
        } finally {
            instrumentation.runOnMainSync { activity?.finish() }
            val restore = prefs.edit()
            for (key in keys) when (val value = previous[key]) {
                is String -> restore.putString(key, value)
                is Boolean -> restore.putBoolean(key, value)
                else -> restore.remove(key)
            }
            check(restore.commit())
            val restoreGuide = guide.edit()
            if (suppress == null) restoreGuide.remove(SiteGuidePreference.DONT_SHOW)
            else restoreGuide.putBoolean(SiteGuidePreference.DONT_SHOW, suppress)
            check(restoreGuide.commit())
        }
    }

    @Test fun firstLaunchSuggestsPhoneLanguageAndKeepsManualChoiceAfterRestart() {
        val prefs = context.getSharedPreferences("site_settings", Context.MODE_PRIVATE)
        val guide = context.getSharedPreferences(SiteGuidePreference.PREFS, Context.MODE_PRIVATE)
        val keys = listOf("ui_language", "onboarding_complete", "skip_welcome", SiteBiometric.PREFERENCE)
        val previous = prefs.all.filterKeys { it in keys }
        val suppress = guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        check(prefs.edit().remove("ui_language").remove("onboarding_complete")
            .remove("skip_welcome").putBoolean(SiteBiometric.PREFERENCE, false).commit())
        check(guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW, true).commit())
        var activity: MainActivity? = null
        fun launch() = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as MainActivity
        fun button(activity: MainActivity, label: String, click: Boolean = false) =
            inspect(activity) { views ->
                val item = views.filterIsInstance<TextView>().firstOrNull {
                    it.isClickable && it.text.toString() == label
                }
                if (click) item?.performClick() == true else item != null
            }
        try {
            val phone = android.content.res.Resources.getSystem().configuration.locales[0]?.language
            val suggested = expectations.firstOrNull { it.code == if (phone == "no") "nb" else phone } ?: expectations.first()
            val manual = if (suggested.code == "en") expectations[1] else expectations.first()
            val first = launch()
            activity = first
            waitFor("phone language on first screen") {
                button(first, suggested.name) && button(first, Labels.text(suggested.code, 151))
            }
            assertFalse(prefs.contains("ui_language"))
            waitFor("open first-run language chooser") { button(first, suggested.name, click = true) }
            select(manual.name, forward = true)
            waitFor("confirm manual first-run language") { button(first, Labels.text(manual.code, 151), click = true) }
            assertEquals(manual.code, prefs.getString("ui_language", null))
            assertTrue(prefs.getBoolean("onboarding_complete", false))
            instrumentation.runOnMainSync { first.finish() }
            waitFor("first activity destroyed") { first.isDestroyed }
            val reopened = launch()
            activity = reopened
            waitFor("main screen uses manually chosen language") {
                inspect(reopened) { views -> views.any { it.contentDescription == manual.settings && it.isClickable } }
            }
        } finally {
            instrumentation.runOnMainSync { activity?.finish() }
            val restore = prefs.edit()
            for (key in keys) when (val value = previous[key]) {
                is String -> restore.putString(key, value)
                is Boolean -> restore.putBoolean(key, value)
                else -> restore.remove(key)
            }
            check(restore.commit())
            val restoreGuide = guide.edit()
            if (suppress == null) restoreGuide.remove(SiteGuidePreference.DONT_SHOW)
            else restoreGuide.putBoolean(SiteGuidePreference.DONT_SHOW, suppress)
            check(restoreGuide.commit())
        }
    }

    private fun pickerText(e: Expectation) = "${e.language} · ${e.name}"

    private fun verify(activity: MainActivity, e: Expectation) {
        waitFor("localized personal settings (${e.code})") { inspect(activity) { views ->
            val texts = views.filterIsInstance<TextView>().map { it.text.toString() }
            views.any { it.contentDescription == e.settings } &&
                pickerText(e) in texts && e.personal in texts &&
                texts.any { it.startsWith("${e.firstName}: ") }
        } }
    }

    private fun View.allViews(): Sequence<View> = sequence {
        yield(this@allViews)
        val group = this@allViews as? ViewGroup ?: return@sequence
        for (index in 0 until group.childCount) yieldAll(group.getChildAt(index).allViews())
    }

    private fun inspect(activity: MainActivity, predicate: (List<View>) -> Boolean): Boolean {
        var result = false
        instrumentation.runOnMainSync {
            result = predicate(activity.window.decorView.allViews().filter { it.isShown }.toList())
        }
        return result
    }

    private fun AccessibilityNodeInfo.walk(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@walk)
        for (index in 0 until childCount) getChild(index)?.let { yieldAll(it.walk()) }
    }

    private fun select(name: String, forward: Boolean) {
        val scroll = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        waitFor("visible picker item $name") {
            val nodes = instrumentation.uiAutomation.rootInActiveWindow?.walk()?.toList().orEmpty()
            val item = nodes.firstOrNull { it.isVisibleToUser && it.text?.toString() == name }
            if (item != null) {
                if (!item.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    val bounds = Rect().also(item::getBoundsInScreen)
                    if (bounds.isEmpty) return@waitFor false
                    val down = SystemClock.uptimeMillis()
                    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                            bounds.exactCenterX(), bounds.exactCenterY(), 0)
                        try { instrumentation.sendPointerSync(event) } finally { event.recycle() }
                    }
                }
                true
            } else {
                nodes.firstOrNull { it.isVisibleToUser && it.isScrollable }?.performAction(scroll)
                false
            }
        }
    }

    private fun waitFor(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 15_000
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return
            SystemClock.sleep(120)
        }
        fail("Timed out: $description")
    }
}
