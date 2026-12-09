package fi.vladi.tarkastussite

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.Project
import fi.vladi.tarkastussite.data.SiteDatabase
import fi.vladi.tarkastussite.data.Worker
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteTodayWorkersTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private fun await(what:String,ready:()->Boolean) {
        val deadline=SystemClock.elapsedRealtime()+12_000L
        while(SystemClock.elapsedRealtime()<deadline){
            if(ready())return
            SystemClock.sleep(80)
        }
        fail("Missing Site Today state: "+what)
    }
    private fun onMain(block:()->Boolean):Boolean {
        var result=false
        instrumentation.runOnMainSync{result=block()}
        return result
    }
    private fun click(root:AccessibilityNodeInfo,caption:String):Boolean {
        val node=root.findAccessibilityNodeInfosByText(caption).firstOrNull{
            it.text?.toString()?.equals(caption,ignoreCase=true)==true
        } ?: return false
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK) ||
            node.parent?.takeIf{it.isClickable}?.performAction(AccessibilityNodeInfo.ACTION_CLICK)==true
    }

    @Test fun todayImmediatelyFollowsCalendarAndRegistersTwoWorkersOnActiveProject(){
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val previous=prefs.all
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        val db=SiteDatabase.get(context);val dao=db.dao()
        val client=Client(name="Today test client")
        val unrelated=Project(clientId=client.id,name="A different project")
        val project=Project(clientId=client.id,name="Today active project")
        val first=Worker(name="Today worker A")
        val second=Worker(name="Today worker B")
        val ids=setOf(first.id,second.id)
        dao.insertClient(client);dao.insertProject(unrelated);dao.insertProject(project)
        dao.insertWorker(first);dao.insertWorker(second)
        prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true)
            .putString("home_project",project.id).remove(SiteBiometric.PREFERENCE).commit()
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val today=LocalDate.now().toString()
        try{
            await("calendar followed by Today and the workers tile"){
                onMain{
                    val root=activity.window.decorView
                    val calendar=root.findViewWithTag<View>("site-home-calendar") ?: return@onMain false
                    val heading=root.findViewWithTag<View>("site-home-today-heading") ?: return@onMain false
                    val parent=heading.parent as ViewGroup
                    assertSame(parent,calendar.parent)
                    assertEquals(parent.indexOfChild(calendar)+1,parent.indexOfChild(heading))
                    root.findViewWithTag<View>("site-home-add-workers")?.performClick()==true
                }
            }
            val workers=Labels.text("en",43)
            val save=Labels.text("en",13)
            await("open worker multi-select from Today's shift form"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                click(root,workers+" (0)")
            }
            await("first worker is offered in the same multi-select dialog"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                click(root,first.name)
            }
            await("second worker remains offered without closing the list"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                click(root,second.name)
            }
            await("save multi-select"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                if(root.findAccessibilityNodeInfosByText(second.name).isEmpty())false else click(root,save)
            }
            await("save Today shift with both workers"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                val caption=root.findAccessibilityNodeInfosByText(workers+" (2)").any{
                    it.text?.contains(first.name)==true && it.text?.contains(second.name)==true
                }
                caption && click(root,save)
            }
            await("both workers registered for today"){
                dao.shifts().count{it.workerId in ids}==2
            }
            val shifts=dao.shifts().filter{it.workerId in ids}
            assertEquals(ids,shifts.map{it.workerId}.toSet())
            assertTrue(shifts.all{it.projectId==project.id && it.date==today})
            await("Today shows the updated worker count"){
                onMain{activity.window.decorView.findViewWithTag<View>("site-home-add-workers")
                    ?.contentDescription?.toString()?.contains(" · 2 · ")==true}
            }
        }finally{
            instrumentation.runOnMainSync{activity.finish()}
            db.runInTransaction(Runnable{
                dao.shifts().filter{it.workerId in ids}.forEach{dao.deleteShift(it.id)}
                val sql=db.openHelper.writableDatabase
                for(id in ids)sql.execSQL("DELETE FROM workers WHERE id=?",arrayOf(id))
                for(id in listOf(unrelated.id,project.id))sql.execSQL("DELETE FROM projects WHERE id=?",arrayOf(id))
                sql.execSQL("DELETE FROM clients WHERE id=?",arrayOf(client.id))
            })
            prefs.edit().apply{
                for(k in listOf("ui_language","onboarding_complete","home_project",SiteBiometric.PREFERENCE)){
                    when(val v=previous[k]){is String->putString(k,v);is Boolean->putBoolean(k,v);else->remove(k)}
                }
            }.commit()
            guide.edit().apply{
                if(oldGuide==null)remove(SiteGuidePreference.DONT_SHOW) else putBoolean(SiteGuidePreference.DONT_SHOW,oldGuide)
            }.commit()
        }
    }
}
