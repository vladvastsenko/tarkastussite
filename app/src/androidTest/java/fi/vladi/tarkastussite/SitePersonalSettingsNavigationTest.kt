package fi.vladi.tarkastussite

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SitePersonalSettingsNavigationTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context=instrumentation.targetContext

    @Test fun headingChevronAndSystemBackReturnToSettingsWithoutLosingProfile() {
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val oldLanguage=prefs.all["ui_language"] as? String
        val oldOnboarding=prefs.all["onboarding_complete"] as? Boolean
        val oldName=prefs.all["profile_first_name"] as? String
        val oldLock=prefs.all[SiteBiometric.PREFERENCE] as? Boolean
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        val name="Navigation Test"
        prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true)
            .putString("profile_first_name",name).remove(SiteBiometric.PREFERENCE).commit()
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        var activity:MainActivity?=null
        try{
            activity=instrumentation.startActivitySync(
                Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ) as MainActivity
            val settings=Labels.text("en",3)
            val edit=Labels.text("en",323)
            val nameText=Labels.text("en",321)+": "+name
            val guideButton=SiteGuideLabels.reminder("en").open
            tap(awaitNode{it.contentDescription?.toString()==settings && it.className?.toString()!=Button::class.java.name})
            awaitNode{it.text?.toString()==guideButton}

            fun enter():AccessibilityNodeInfo {
                tap(awaitNode{it.text?.toString()==edit})
                awaitNode{it.text?.toString()==nameText}
                return awaitNode{it.contentDescription?.toString()==settings && it.className?.toString()==Button::class.java.name}
            }

            val back=enter()
            assertTrue(back.isClickable)
            tap(back)
            awaitNode{it.text?.toString()==guideButton}

            enter()
            command("input keyevent 4")
            awaitNode{it.text?.toString()==guideButton}
            assertEquals(name,prefs.getString("profile_first_name",null))
        }finally{
            instrumentation.runOnMainSync{activity?.finish()}
            prefs.edit().apply{
                if(oldLanguage==null)remove("ui_language") else putString("ui_language",oldLanguage)
                if(oldOnboarding==null)remove("onboarding_complete") else putBoolean("onboarding_complete",oldOnboarding)
                if(oldName==null)remove("profile_first_name") else putString("profile_first_name",oldName)
                if(oldLock==null)remove(SiteBiometric.PREFERENCE) else putBoolean(SiteBiometric.PREFERENCE,oldLock)
            }.commit()
            guide.edit().apply{
                if(oldGuide==null)remove(SiteGuidePreference.DONT_SHOW) else putBoolean(SiteGuidePreference.DONT_SHOW,oldGuide)
            }.commit()
        }
    }

    private fun command(value:String){
        android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(value)).use{
            it.readBytes()
        }
    }

    private fun tap(node:AccessibilityNodeInfo){
        val bounds=Rect()
        node.getBoundsInScreen(bounds)
        assertFalse(bounds.isEmpty)
        command("input tap ${bounds.centerX()} ${bounds.centerY()}")
    }

    private fun awaitNode(matches:(AccessibilityNodeInfo)->Boolean):AccessibilityNodeInfo {
        fun find(node:AccessibilityNodeInfo?):AccessibilityNodeInfo? {
            node ?: return null
            if(node.isVisibleToUser && matches(node))return node
            for(i in 0 until node.childCount)find(node.getChild(i))?.let{return it}
            return null
        }
        val deadline=SystemClock.elapsedRealtime()+15_000
        while(SystemClock.elapsedRealtime()<deadline){
            find(instrumentation.uiAutomation.rootInActiveWindow)?.let{return it}
            SystemClock.sleep(100)
        }
        throw AssertionError("Expected visible settings node was not found")
    }
}
