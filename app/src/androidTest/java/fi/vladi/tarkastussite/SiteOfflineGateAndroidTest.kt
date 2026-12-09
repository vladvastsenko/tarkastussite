package fi.vladi.tarkastussite

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteOfflineGateAndroidTest {
    @Test fun developerFreePersistsInPrivatePreferencesAndSuppressesAnActiveTrial(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="site_test_mode_fixture_"+java.util.UUID.randomUUID()
        val prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE)
        val tester=AccountStatus(true,true,"vlad.vastsenko@gmail.com","tester-fixture",true,true)
        val trial=GuestTrial.start(null,GuestTrial.Time(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),1))
        assertTrue(GuestTrial.active(trial))
        try{
            assertTrue(DeveloperPremium.selection(prefs).select(true,tester,true))
            val restored=DeveloperPremium.selection(context.getSharedPreferences(name,Context.MODE_PRIVATE))
            assertTrue(restored.free(true,tester))
            assertFalse(siteOfflineEntitled(restored.free(true,tester),restored.premium(true,tester),GuestTrial.active(trial)))
            assertTrue(restored.select(true,tester,false))
            assertTrue(siteOfflineEntitled(restored.free(true,tester),restored.premium(true,tester),GuestTrial.active(trial)))
        }finally{context.deleteSharedPreferences(name)}
    }

    @Suppress("DEPRECATION")
    @Test fun gateBlocksInputWithoutDiscardingTheActiveWorkForm() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val oldLanguage=prefs.all["ui_language"] as? String
        val oldOnboarding=prefs.all["onboarding_complete"] as? Boolean
        val oldLock=prefs.all[SiteBiometric.PREFERENCE] as? Boolean
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true).remove(SiteBiometric.PREFERENCE).commit()
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        val fields=MainActivity::class.java
        fun method(name:String)=fields.getDeclaredMethod(name).apply{isAccessible=true}
        val gateField=fields.getDeclaredField("offlineDialog").apply{isAccessible=true}
        var draftWindow:AlertDialog?=null
        try{
            instrumentation.runOnMainSync{
                // The no-SDK test flavor has no real Firebase, Play or Android network traffic.
                // Inject only Free availability and the validated result; exercise real Activity/dialog code.
                val account=method("getAccount").invoke(activity) as SiteAccount
                assertFalse("This test runs against the no-SDK CI variant",account.enabled)
                val enabled=SiteAccount::class.java.getDeclaredField("enabled").apply{isAccessible=true}
                val net=method("getInternet").invoke(activity) as SiteValidatedInternet
                val online=SiteValidatedInternet::class.java.getDeclaredField("online").apply{isAccessible=true}
                val update=method("showOrHideOfflineGate")
                enabled.setBoolean(account,true)
                try{
                    update.invoke(activity) // offline on first sample
                    val startup=gateField.get(activity) as AlertDialog
                    assertTrue(startup.isShowing)
                    val copy=SiteOfflineLabels.get("en")
                    val info=fields.getDeclaredMethod("offlinePremiumInfo",SiteOfflineLabels.Copy::class.java)
                        .apply{isAccessible=true}.invoke(activity,copy) as AlertDialog
                    info.show()
                    try {
                        fun matches(text:String)=arrayListOf<android.view.View>().also {
                            info.window!!.decorView.findViewsWithText(it,text,android.view.View.FIND_VIEWS_WITH_TEXT)
                        }
                        assertTrue(matches(copy.network).isNotEmpty())
                        assertTrue("No paid subscription route in the no-SDK build",matches(copy.subscription).isEmpty())
                    } finally { info.dismiss() }
                    online.setBoolean(net,true)
                    update.invoke(activity)
                    assertFalse(startup.isShowing)
                    val input=EditText(activity).apply{setText("An unfinished project report")}
                    val work=method("workDialog").invoke(activity) as AlertDialog.Builder
                    draftWindow=work.setView(input).setPositiveButton("Save",null).show()
                    online.setBoolean(net,false)
                    update.invoke(activity)
                    val gate=gateField.get(activity) as AlertDialog
                    assertTrue(gate.isShowing)
                    val trialField=fields.getDeclaredField("guestTrial").apply{isAccessible=true}
                    val trial=GuestTrial.start(null,GuestTrial.Time(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),1))
                    trialField.set(activity,trial)
                    update.invoke(activity)
                    assertFalse("Active guest trial also unlocks offline work",gate.isShowing)
                    assertFalse("The guest timer cannot grant the account-bound Drive lease",account.premium())
                    trialField.set(activity,trial?.copy(remaining=0L))
                    update.invoke(activity)
                    val expiredGate=gateField.get(activity) as AlertDialog
                    assertTrue("Free restriction returns when the trial expires",expiredGate.isShowing)
                    activity.onBackPressed()
                    assertTrue("Underlying activity Back does not dismiss the gate",expiredGate.isShowing)
                    assertTrue(draftWindow!!.window!!.callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_ENTER)))
                    assertEquals("An unfinished project report",input.text.toString())
                    online.setBoolean(net,true)
                    update.invoke(activity)
                    assertFalse(expiredGate.isShowing)
                    assertTrue(draftWindow!!.isShowing)
                    assertEquals("An unfinished project report",input.text.toString())
                }finally{enabled.setBoolean(account,false)}
            }
        }finally{
            instrumentation.runOnMainSync {draftWindow?.dismiss();activity.finish()}
            prefs.edit().apply{
                if(oldLanguage==null)remove("ui_language") else putString("ui_language",oldLanguage)
                if(oldOnboarding==null)remove("onboarding_complete") else putBoolean("onboarding_complete",oldOnboarding)
                if(oldLock==null)remove(SiteBiometric.PREFERENCE) else putBoolean(SiteBiometric.PREFERENCE,oldLock)
            }.commit()
            guide.edit().apply{
                if(oldGuide==null)remove(SiteGuidePreference.DONT_SHOW) else putBoolean(SiteGuidePreference.DONT_SHOW,oldGuide)
            }.commit()
        }
    }
}
