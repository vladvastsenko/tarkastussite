package fi.vladi.tarkastussite

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DriveWorkspaceSettingsTest {
    private fun View.allViews(): Sequence<View> = sequence {
        yield(this@allViews)
        val group=this@allViews as? ViewGroup ?: return@sequence
        for(i in 0 until group.childCount)yieldAll(group.getChildAt(i).allViews())
    }

    @Test fun normalSettingsContainOnlyUserFacingDriveActions() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val oldLang=prefs.getString("ui_language",null)
        val hadOnboarding=prefs.contains("onboarding_complete")
        val onboarded=prefs.getBoolean("onboarding_complete",false)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try{
            val deadline=SystemClock.elapsedRealtime()+12_000L
            var opened=false
            while(!opened && SystemClock.elapsedRealtime()<deadline){
                instrumentation.runOnMainSync{
                    val views=activity.window.decorView.allViews()
                    opened=views.filterIsInstance<TextView>().any{it.text=="Google Drive" && it.isShown}
                    if(!opened)activity.window.decorView.allViews().firstOrNull{it.isShown && it.contentDescription=="Settings"}?.performClick()
                }
                if(!opened)SystemClock.sleep(100)
            }
            assertTrue("Google Drive settings should be visible",opened)
            instrumentation.runOnMainSync {
                fun texts()=activity.window.decorView.allViews().filterIsInstance<TextView>().filter{it.isShown}.map{it.text.toString()}.toList()
                val technical=listOf("Advanced","Workspace UUID","Revision history","Exchange log","Export TEP project","Import TEP","Local PDF documents")
                assertTrue(texts().any{it.startsWith("Shared folder:")})
                assertTrue(SiteBackupLabels.title("en") in texts())
                assertFalse("Free must not create personal ZIP backups",Labels.text("en",263) in texts())
                assertFalse("Free must not restore personal ZIP backups",Labels.text("en",264) in texts())
                assertFalse("No direct publication or arbitrary file picker in the shared-folder settings",texts().any{
                    it==CommonDrivePdf.publishLabel("en") || it==DrivePdfLabels.get("en").open
                })
                assertTrue("Folder settings must not contain a technical submenu",technical.none{text->texts().any{it.startsWith(text)}})
            }
        }finally{
            instrumentation.runOnMainSync{activity.finish()}
            guide.edit().apply{
                if(oldGuide==null)remove(SiteGuidePreference.DONT_SHOW)
                else putBoolean(SiteGuidePreference.DONT_SHOW,oldGuide)
            }.commit()
            prefs.edit().apply{
                if(oldLang==null)remove("ui_language") else putString("ui_language",oldLang)
                if(hadOnboarding)putBoolean("onboarding_complete",onboarded) else remove("onboarding_complete")
            }.commit()
        }
    }
}
