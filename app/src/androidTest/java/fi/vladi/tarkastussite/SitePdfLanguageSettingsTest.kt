package fi.vladi.tarkastussite

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.SiteTask
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SitePdfLanguageSettingsTest {
    private fun View.allViews(): Sequence<View> = sequence {
        yield(this@allViews)
        val group=this@allViews as? ViewGroup ?: return@sequence
        for(i in 0 until group.childCount)yieldAll(group.getChildAt(i).allViews())
    }

    @Test fun separatePdfSettingsExposeDocumentLanguageAndPdfUsesSavedLocaleWithoutPrompt() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val keys=listOf("ui_language","document_language","onboarding_complete",SiteBiometric.PREFERENCE)
        val old=prefs.all.filterKeys{it in keys}
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        prefs.edit().putString("ui_language","en").putString("document_language","fi")
            .putBoolean("onboarding_complete",true).putBoolean(SiteBiometric.PREFERENCE,false).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val before=context.cacheDir.listFiles().orEmpty().map{it.name}.toSet()
        try{
            val deadline=SystemClock.elapsedRealtime()+12_000L
            var opened=false
            while(!opened && SystemClock.elapsedRealtime()<deadline){
                instrumentation.runOnMainSync{
                    val views=activity.window.decorView.allViews().filter{it.isShown}.toList()
                    opened=views.filterIsInstance<TextView>().any{it.text==PdfLayoutLabels.get("en",0)}
                    if(!opened)views.firstOrNull{it.contentDescription=="Settings"}?.performClick()
                }
                if(!opened)SystemClock.sleep(100)
            }
            assertTrue("The settings entry point must expose a separate PDF layout block",opened)
            instrumentation.runOnMainSync {
                val views=activity.window.decorView.allViews().filterIsInstance<TextView>()
                requireNotNull(views.firstOrNull{it.text==PdfLayoutLabels.get("en",0)}).performClick()
                val texts=activity.window.decorView.allViews().filterIsInstance<TextView>().map{it.text.toString()}.toSet()
                assertTrue("Document language (PDF) · Suomi" in texts)
                assertFalse("Interface language · English" in texts)
                val entry=MainActivity::class.java.getDeclaredMethod("exportTasks",List::class.java).apply{isAccessible=true}
                entry.invoke(activity,listOf(SiteTask(projectId="language-test",title="PDF language fixture",
                    startDate="2026-01-01",endDate="2026-01-02")))
            }
            // A finite poll: if the old language prompt appears, no PDF is ever generated.
            var file:java.io.File?=null
            for(attempt in 0 until 150){
                file=context.cacheDir.listFiles().orEmpty().firstOrNull{
                    it.name.startsWith("tasks-") && it.extension=="pdf" && it.name !in before && it.length()>0
                }
                if(file!=null)break
                SystemClock.sleep(100)
            }
            val generated=requireNotNull(file){"No PDF was generated without a per-export choice"}
            instrumentation.waitForIdleSync()
            // Wait for the worker to close the PDF before verifying the resulting pages.
            val done=MainActivity::class.java.getDeclaredField("busy").apply{isAccessible=true}
            var closed=false
            for(attempt in 0 until 150){
                instrumentation.runOnMainSync { closed=!done.getBoolean(activity) }
                if(closed)break
                SystemClock.sleep(100)
            }
            assertTrue("PDF export did not finish",closed)
            PdfRenderer(ParcelFileDescriptor.open(generated,ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                assertTrue(renderer.pageCount>0)
                if(Build.VERSION.SDK_INT>=35)renderer.openPage(0).use { page ->
                    val text=PdfLanguageTextApi35.read(page)
                    assertTrue("PDF uses saved Finnish despite English interface: "+text,text.contains(Labels.text("fi",63)))
                }
            }
            val saveLabel=Labels.text("en",40)
            fun visible(text:String)=instrumentation.uiAutomation.rootInActiveWindow
                ?.findAccessibilityNodeInfosByText(text).orEmpty().firstOrNull {
                    it.isVisibleToUser && it.text?.toString()==text
                }
            val saveDeadline=SystemClock.elapsedRealtime()+8000L
            var openedDestinations=false
            while(!openedDestinations && SystemClock.elapsedRealtime()<saveDeadline){
                val button=visible(saveLabel)
                if(button!=null && button.isEnabled && button.isClickable){
                    openedDestinations=button.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                }
                if(!openedDestinations)SystemClock.sleep(70)
            }
            assertTrue("The PDF preview must expose the Save PDF action",openedDestinations)
            val destinations=SitePdfDestination.labels("en")
            val choiceDeadline=SystemClock.elapsedRealtime()+5000L
            var choices=false
            while(!choices && SystemClock.elapsedRealtime()<choiceDeadline){
                choices=visible(destinations.device)!=null && visible(destinations.shared)!=null
                if(!choices)SystemClock.sleep(70)
            }
            assertTrue("Save PDF must offer local and shared destinations",choices)
        }finally{
            instrumentation.runOnMainSync{activity.finish()}
            context.cacheDir.listFiles().orEmpty().filter{it.name.startsWith("tasks-") && it.name !in before}.forEach{it.delete()}
            val edit=prefs.edit()
            for(key in keys){
                when(val saved=old[key]){
                    is String->edit.putString(key,saved)
                    is Boolean->edit.putBoolean(key,saved)
                    else->edit.remove(key)
                }
            }
            edit.commit()
            guide.edit().apply{
                if(oldGuide==null)remove(SiteGuidePreference.DONT_SHOW) else putBoolean(SiteGuidePreference.DONT_SHOW,oldGuide)
            }.commit()
        }
    }
}

// Keep API 35-only text result types out of the test runner's reflected methods on Android 8.
@androidx.annotation.RequiresApi(35)
private object PdfLanguageTextApi35 {
    fun read(page:PdfRenderer.Page):String=page.textContents.joinToString(" "){it.text}
}
