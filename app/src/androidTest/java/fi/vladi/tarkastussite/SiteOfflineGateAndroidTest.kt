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
        val trial=GuestTrial.start(null,GuestTrial.Time(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),1))
        assertTrue(GuestTrial.active(trial))
        try{
            assertTrue(DeveloperPremium.selection(prefs).select(true,true))
            val restored=DeveloperPremium.selection(context.getSharedPreferences(name,Context.MODE_PRIVATE))
            assertTrue(restored.free(true))
            assertFalse(siteOfflineEntitled(restored.free(true),restored.premium(true),GuestTrial.active(trial)))
            assertTrue(restored.select(true,false))
            assertTrue(siteOfflineEntitled(restored.free(true),restored.premium(true),GuestTrial.active(trial)))
        }finally{context.deleteSharedPreferences(name)}
    }

    @Test fun freeFileRoutesUseLocalDocumentsUiAndRejectDriveResults() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val photo=SiteLocalDocuments.restrict(context,SitePhotoSources.filesIntent())
        val pdf=SiteLocalDocuments.restrict(context,SitePdfDestination.deviceIntent("sample.pdf"))
        for(intent in listOf(photo,pdf)){
            assertTrue(intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false))
            assertTrue(intent.component!!.packageName in setOf("com.android.documentsui","com.google.android.documentsui"))
        }
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,photo.action)
        assertEquals(Intent.ACTION_CREATE_DOCUMENT,pdf.action)
        assertTrue(SitePdfDestination.isLocalDestination(android.net.Uri.parse(
            "content://com.android.externalstorage.documents/document/primary%3ADownload%2Fsample.pdf"
        )))
        assertFalse(SitePdfDestination.isLocalDestination(android.net.Uri.parse(
            "content://com.google.android.apps.docs.storage/document/remote"
        )))
        assertEquals(setOf("Back","Назад","Takaisin"),setOf("en","ru","fi").map { SiteOfflineLabels.get(it).back }.toSet())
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
                // The default debug build does not use real Play checkout.
                // Inject only Free availability and the validated result; exercise real Activity/dialog code.
                val account=method("getPremium").invoke(activity) as SitePremium
                assertFalse("This test runs against the no-SDK CI variant",account.enabled)
                val enabled=SitePremium::class.java.getDeclaredField("enabled").apply{isAccessible=true}
                val net=method("getInternet").invoke(activity) as SiteValidatedInternet
                val online=SiteValidatedInternet::class.java.getDeclaredField("online").apply{isAccessible=true}
                val update=method("showOrHideOfflineGate")
                enabled.setBoolean(account,true)
                try{
                    online.setBoolean(net,false)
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
                    assertFalse("The guest timer does not confer a paid subscription",account.premium())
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
                    online.setBoolean(net,false)
                    update.invoke(activity)
                    val modal=gateField.get(activity) as AlertDialog
                    val matches=ArrayList<android.view.View>()
                    modal.window!!.decorView.findViewsWithText(matches,"Open an existing PDF",android.view.View.FIND_VIEWS_WITH_TEXT)
                    assertTrue("No ready PDF command in offline Free",matches.isEmpty())
                    assertEquals("Back",(modal.window!!.decorView.findViewWithTag<android.widget.Button>("site-offline-back")).text)
                    modal.window!!.decorView.findViewWithTag<android.view.View>("site-offline-back").performClick()
                    assertFalse(modal.isShowing)
                    assertFalse(draftWindow!!.isShowing)
                    val home=activity.window.decorView.findViewWithTag<android.view.ViewGroup>("site-offline-home")
                    assertNotNull(home)
                    fun matching(view:android.view.View,predicate:(android.view.View)->Boolean):List<android.view.View> =
                        (if(predicate(view))listOf(view) else emptyList())+
                            (if(view is android.view.ViewGroup)(0 until view.childCount).flatMap{matching(view.getChildAt(it),predicate)} else emptyList())
                    assertTrue(matching(home){it is android.widget.TextView && it.text==copy.title}.isNotEmpty())
                    val module=SiteNavigation.homeGroups.first().modules.first()
                    val tile=matching(home){it.contentDescription==Labels.text("en",module.label)}.single()
                    assertFalse(tile.isEnabled)
                    assertFalse(tile.performClick())
                    assertFalse(method("sharedWorkspaceAllowed").invoke(activity) as Boolean)
                    online.setBoolean(net,true)
                    update.invoke(activity)
                    assertNull(activity.window.decorView.findViewWithTag<android.view.View>("site-offline-home"))
                    assertFalse("Online alone does not grant Drive in Free",method("sharedWorkspaceAllowed").invoke(activity) as Boolean)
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
