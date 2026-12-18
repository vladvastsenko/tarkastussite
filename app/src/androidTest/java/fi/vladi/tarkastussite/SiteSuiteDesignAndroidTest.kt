package fi.vladi.tarkastussite

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteSuiteDesignAndroidTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context=instrumentation.targetContext

    private fun View.all(): Sequence<View> = sequence {
        yield(this@all)
        val parent=this@all as? ViewGroup ?: return@sequence
        for(i in 0 until parent.childCount)yieldAll(parent.getChildAt(i).all())
    }

    private fun await(check:()->Boolean) {
        val deadline=SystemClock.elapsedRealtime()+12_000L
        while(SystemClock.elapsedRealtime()<deadline){
            var ready=false
            instrumentation.runOnMainSync{ready=check()}
            if(ready){instrumentation.waitForIdleSync();return}
            SystemClock.sleep(80)
        }
        fail("The expected Site screen did not appear")
    }

    private fun assertBrandBar(activity:MainActivity) {
        val mark = activity.window.decorView.all().filterIsInstance<ImageView>().single {
            it.isShown && it.contentDescription == "Tarkastus Site"
        }
        val bar = mark.parent as View
        assertFalse(bar.all().filterIsInstance<TextView>().any {
            it.isShown && (it.text == "Tarkastus Site" || it.text == "T")
        })
        assertEquals("Tarkastus Site", activity.applicationInfo.loadLabel(activity.packageManager).toString())
        val background = (bar.background as GradientDrawable).color!!.defaultColor
        val canvas = ((bar.parent as View).background as ColorDrawable).color
        assertEquals(0xffe0f0e5.toInt(), background)
        assertEquals(0xfff0f7f1.toInt(), canvas)
        val size=(32*activity.resources.displayMetrics.density+0.5f).toInt()
        assertEquals(size,mark.width)
        assertEquals(size,mark.height)
        assertEquals(ImageView.ScaleType.FIT_CENTER,mark.scaleType)
        assertNotNull(mark.drawable)
    }

    private fun capture(name:String) {
        val tag=InstrumentationRegistry.getArguments().getString("suiteCapture") ?: "phone"
        require(tag in setOf("phone","narrow", "landscape"))
        require(name in setOf("home-calendar","calendar-editor","settings","shared-pdf-picker","home-modules"))
        // AGP uninstalls the target package after tests. Save the actual framebuffer
        // through UiAutomation's shell, outside the app sandbox, before teardown.
        val command="screencap -p /data/local/tmp/site-suite-$tag-$name.png"
        val fd=instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(fd).use{it.readBytes()}
    }

    @Test fun siteHomeCalendarAndSettingsRenderAndStayNavigable() {
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val previous=prefs.all
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        val lang=InstrumentationRegistry.getArguments().getString("suiteLanguage") ?: "ru"
        prefs.edit().putString("ui_language",lang).putBoolean("onboarding_complete",true).remove(SiteBiometric.PREFERENCE).commit()
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val t={id:Int->Labels.text(lang,id)}
        val scenario=InstrumentationRegistry.getArguments().getString("suiteCapture")
        val configuration=activity.resources.configuration
        try{
            if(scenario=="narrow"){
                assertTrue(configuration.screenWidthDp<=330)
                assertTrue(configuration.fontScale>=1.49f)
            }
            if(scenario=="landscape"){
                assertEquals(Configuration.ORIENTATION_LANDSCAPE,configuration.orientation)
                assertTrue(configuration.screenWidthDp>=900)
            }
            await{activity.window.decorView.all().filterIsInstance<TextView>().any{it.text==t(345) && it.isShown}}
            instrumentation.runOnMainSync{assertBrandBar(activity as MainActivity)}
            capture("home-calendar")
            if(lang=="en" && scenario=="phone"){
                val frame=activity.window.decorView
                val x=frame.width/2
                fun swipe(up:Boolean){
                    val a=if(up)frame.height*83/100 else frame.height*30/100
                    val b=if(up)frame.height*31/100 else frame.height*84/100
                    val fd=instrumentation.uiAutomation.executeShellCommand("input swipe $x $a $x $b 500")
                    ParcelFileDescriptor.AutoCloseInputStream(fd).use{it.readBytes()}
                    SystemClock.sleep(450)
                    instrumentation.waitForIdleSync()
                }
                fun visible(text:String)=instrumentation.uiAutomation.rootInActiveWindow
                    ?.findAccessibilityNodeInfosByText(text).orEmpty().any{it.text?.toString()==text && it.isVisibleToUser}
                repeat(6){if(!visible(t(274)) || !visible(t(63)))swipe(true)}
                assertTrue("Site management heading is not visible",visible(t(274)))
                assertTrue("Task planning module is not visible",visible(t(63)))
                capture("home-modules")
                repeat(6){if(!visible(t(345)))swipe(false)}
                assertTrue("Calendar header is not visible",visible(t(345)))
            }
            instrumentation.runOnMainSync{
                val views=activity.window.decorView.all().toList()
                val density=activity.resources.displayMetrics.density
                val date=views.first{it.isClickable && it.contentDescription?.toString()?.substringBefore(" ·")?.matches(Regex("[0-9]{4}-[0-9]{2}-01"))==true}
                assertTrue("Calendar must keep a 48dp hit area; width=${date.width} height=${date.height} density=$density",
                    date.width+1>=SiteSuiteStyle.TOUCH*density && date.height+1>=SiteSuiteStyle.TOUCH*density)
                assertTrue(date.performClick())
            }
            // Date one may have fixture events on device; the calendar editor remains reachable.
            val expiry=SystemClock.elapsedRealtime()+8_000L
            var opened=false
            while(!opened && SystemClock.elapsedRealtime()<expiry){
                val root=instrumentation.uiAutomation.rootInActiveWindow
                val matches=root?.findAccessibilityNodeInfosByText(t(346)).orEmpty().filter{it.text?.toString()==t(346)}
                if(matches.any{!it.isClickable}) opened=true
                else if(matches.size==1 && matches[0].isClickable)matches[0].performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                SystemClock.sleep(70)
            }
            assertTrue("Calendar editor not opened",opened)
            if(configuration.screenWidthDp<=360 || configuration.fontScale>=1.3f){
                val titleArea=instrumentation.uiAutomation.rootInActiveWindow
                fun hasIcon(node:android.view.accessibility.AccessibilityNodeInfo?):Boolean =
                    node!=null && ((node.isVisibleToUser && node.contentDescription?.toString()=="Tarkastus Site") ||
                        (0 until node.childCount).any{hasIcon(node.getChild(it))})
                assertTrue("The calendar title area retains the accessible Site icon",hasIcon(titleArea))
            }
            capture("calendar-editor")
            val cancel=instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(t(14)).orEmpty()
                .firstOrNull{it.text?.toString()==t(14) && it.isClickable}
            assertTrue(checkNotNull(cancel).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
            await{
                activity.window.decorView.all().firstOrNull{it.isShown && it.contentDescription==t(3)}?.performClick()==true
            }
            await{activity.window.decorView.all().filterIsInstance<TextView>().any{it.text=="Google Drive" && it.isShown}}
            instrumentation.runOnMainSync{assertBrandBar(activity as MainActivity)}
            capture("settings")
            val folder = SharedPdfPicker.caption("Fixture Folder", true)
            val longName = SharedPdfPicker.caption(
                "Fixture — example project documentation with a long sample name and multiple words for wrapping.pdf", false
            )
            var selected = -1
            var refreshCount = 0
            var backCount = 0
            lateinit var dialog: AlertDialog
            fun open(rows:List<String>) {
                dialog = SharedPdfPicker.show(
                    activity, AlertDialog.Builder(activity), SharedPdfPicker.ROOT_TITLE, lang,
                    rows, if (rows.isEmpty()) t(15) else null,
                    { selected = it }, { refreshCount++ }, { backCount++ },
                )
            }
            try {
                instrumentation.runOnMainSync { open(listOf(folder, longName, SharedPdfPicker.caption("Fixture-Two.pdf", false))) }
                await { (dialog.window?.decorView?.all()?.filterIsInstance<ListView>()?.firstOrNull()?.childCount ?: 0) >= 2 }
                capture("shared-pdf-picker")
                instrumentation.runOnMainSync {
                    val decor = checkNotNull(dialog.window).decorView
                    val list = decor.all().filterIsInstance<ListView>().single()
                    val first = list.getChildAt(0) as TextView
                    val second = list.getChildAt(1) as TextView
                    val density = activity.resources.displayMetrics.density
                    assertEquals(folder, first.text.toString())
                    assertEquals(longName, second.text.toString())
                    assertTrue(first.height + 1 >= 48 * density)
                    assertTrue(second.layout.getLineEnd(second.lineCount - 1) == longName.length)
                    if(scenario=="narrow")assertTrue(second.lineCount > 1)
                    assertTrue(list.performItemClick(second, 1, list.adapter.getItemId(1)))
                    assertEquals(1, selected)
                    open(emptyList())
                    val copy = DrivePdfLabels.browser(lang)
                    val refreshed = checkNotNull(dialog.window).decorView.all().filterIsInstance<Button>()
                        .single { it.text == copy.refresh }
                    assertTrue(refreshed.performClick())
                    assertEquals(1, refreshCount)
                    open(listOf(folder))
                    val backButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                    assertEquals("← " + copy.back, backButton.text.toString())
                    assertTrue(backButton.performClick())
                }
                instrumentation.waitForIdleSync()
                assertEquals(1, backCount)
            } finally {
                instrumentation.runOnMainSync { dialog.dismiss() }
            }
        }finally{
            instrumentation.runOnMainSync{activity.finish()}
            prefs.edit().apply{
                for(k in listOf("ui_language","onboarding_complete",SiteBiometric.PREFERENCE)){
                    when(val v=previous[k]){is String->putString(k,v);is Boolean->putBoolean(k,v);else->remove(k)}
                }
            }.commit()
            guide.edit().apply{
                if(oldGuide==null)remove(SiteGuidePreference.DONT_SHOW) else putBoolean(SiteGuidePreference.DONT_SHOW,oldGuide)
            }.commit()
        }
    }

    @Test fun all25LocalesWrapAtLargeFontAndNarrowWidth() {
        instrumentation.runOnMainSync{
            val scaled=context.createConfigurationContext(Configuration(context.resources.configuration).apply{fontScale=1.5f})
            val unit=scaled.resources.displayMetrics.density
            val modules=SiteNavigation.homeGroups.flatMap{it.modules}
            assertEquals(25,Labels.names.size)
            val one=View.MeasureSpec.makeMeasureSpec((288*unit).toInt(),View.MeasureSpec.EXACTLY)
            val flexible=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED)
            for(lang in Labels.names.keys){
                val caption=modules.map{Labels.text(lang,it.label)}.maxBy{it.length}
                val row=LinearLayout(scaled).apply{
                    orientation=LinearLayout.HORIZONTAL;minimumHeight=(64*unit).toInt()
                    setPadding((12*unit).toInt(),0,(12*unit).toInt(),0)
                }
                row.addView(SiteModuleIcon(scaled,1,SiteSuiteStyle.ACCENT),LinearLayout.LayoutParams((24*unit).toInt(),(24*unit).toInt()))
                val label=TextView(scaled).apply{text=caption;SiteSuiteStyle.text(this,16f)}
                row.addView(label,LinearLayout.LayoutParams(0,-2,1f))
                row.measure(one,flexible);row.layout(0,0,row.measuredWidth,row.measuredHeight)
                assertTrue("clipped label in $lang",label.layout.getLineEnd(label.lineCount-1)==caption.length)
                val control=Button(scaled).apply{text=caption;SiteSuiteStyle.button(this)}
                control.measure(one,flexible);control.layout(0,0,control.measuredWidth,control.measuredHeight)
                assertTrue("short or clipped control in $lang",control.height+1>=48*unit && control.layout.getLineEnd(control.lineCount-1)==caption.length)
            }
            assertEquals(1,SiteSuiteStyle.columns(320,1.0f))
            assertEquals(1,SiteSuiteStyle.columns(760,1.5f))
            assertEquals(2,SiteSuiteStyle.columns(450,1.0f))
        }
    }
}
