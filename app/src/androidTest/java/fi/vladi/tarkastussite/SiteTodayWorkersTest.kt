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

    @Test fun manualShiftAddsNewWorkerWithoutClosingFormAndCancelDoesNotRegisterWorker(){
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val previous=prefs.all
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        val db=SiteDatabase.get(context);val dao=db.dao()
        val client=Client(name="Manual shift inline worker test")
        val project=Project(clientId=client.id,name="Manual shift inline worker project")
        val name="Manual shift worker "+java.util.UUID.randomUUID().toString().take(8)
        dao.insertClient(client);dao.insertProject(project)
        prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true)
            .putString("home_project",project.id).remove(SiteBiometric.PREFERENCE).commit()
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val save=Labels.text("en",13)
        val cancel=Labels.text("en",14)
        val workers=Labels.text("en",43)
        fun activeClick(caption:String)=instrumentation.uiAutomation.rootInActiveWindow?.let{click(it,caption)}==true
        fun openAndStage(){
            await("open manual shift from Today"){
                onMain{
                    val root=activity.window.decorView
                    root.hasWindowFocus() && root.findViewWithTag<View>("site-home-add-workers")?.performClick()==true
                }
            }
            await("Add worker inside the manual shift"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                root.findAccessibilityNodeInfosByText(Labels.text("en",45)).isNotEmpty() &&
                    root.findAccessibilityNodeInfosByText(Labels.text("en",327)).firstOrNull{it.isClickable}
                        ?.performAction(AccessibilityNodeInfo.ACTION_CLICK)==true
            }
            await("enter the new employee name"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                fun byCaption(node:AccessibilityNodeInfo):AccessibilityNodeInfo? {
                    if(node.isEditable && node.contentDescription?.toString()==Labels.text("en",330))return node
                    for(i in 0 until node.childCount)node.getChild(i)?.let{child->byCaption(child)?.let{return it}}
                    return null
                }
                val field=byCaption(root) ?: return@await false
                field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,android.os.Bundle().apply{
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,name)
                })
            }
            await("save the worker entry"){activeClick(save)}
            await("new worker is already selected in the same shift form"){
                instrumentation.uiAutomation.rootInActiveWindow
                    ?.findAccessibilityNodeInfosByText(workers+" (1)")
                    ?.any{it.text?.contains(name)==true}==true
            }
        }
        try{
            openAndStage()
            assertFalse(dao.workers().any{it.name==name})
            await("cancel the manual shift"){activeClick(cancel)}
            openAndStage()
            await("save the whole shift"){activeClick(save)}
            await("shift saved against the newly registered worker"){
                val person=dao.workers().singleOrNull{it.name==name} ?: return@await false
                dao.shifts().singleOrNull{it.workerId==person.id}?.let{
                    it.projectId==project.id && it.date==LocalDate.now().toString()
                }==true
            }
        }finally{
            instrumentation.runOnMainSync{activity.finish()}
            db.runInTransaction(Runnable{
                dao.shifts().filter{it.projectId==project.id}.forEach{dao.deleteShift(it.id)}
                val sql=db.openHelper.writableDatabase
                sql.execSQL("DELETE FROM workers WHERE name=?",arrayOf(name))
                sql.execSQL("DELETE FROM projects WHERE id=?",arrayOf(project.id))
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
