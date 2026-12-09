package fi.vladi.tarkastussite

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.Project
import fi.vladi.tarkastussite.data.SiteDatabase
import fi.vladi.tarkastussite.data.SiteDefect
import fi.vladi.tarkastussite.data.Worker
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteDefectScreenTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private fun View.all():Sequence<View> = sequence {
        yield(this@all)
        val parent=this@all as? ViewGroup ?: return@sequence
        for(i in 0 until parent.childCount)yieldAll(parent.getChildAt(i).all())
    }
    private fun await(what:String,ready:()->Boolean) {
        val deadline=SystemClock.elapsedRealtime()+12_000L
        while(SystemClock.elapsedRealtime()<deadline){
            if(ready())return
            SystemClock.sleep(80)
        }
        fail("Missing Site defects screen state: "+what)
    }

    @Test fun siteManagementOpensStandaloneFindingAndAllThreePhotoSources(){
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val previous=prefs.all
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        val appDb=SiteDatabase.get(context);val dao=appDb.dao()
        val client=Client(name="Fixture defect client")
        val project=Project(clientId=client.id,name="Fixture defect project")
        val worker=Worker(name="Fixture assigned worker")
        val defect=SiteDefect(projectId=project.id,workerId=worker.id,kind="violation",date="2026-12-08",
            location="Fixture floor",description="Fixture violation in Site")
        dao.insertClient(client);dao.insertProject(project);dao.insertWorker(worker);dao.saveSiteDefect(defect,false)
        prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true)
            .remove("home_project").remove(SiteBiometric.PREFERENCE).commit()
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try{
            val label=SiteDefectLabels.get("en").title
            await("management tile"){
                var clicked=false
                instrumentation.runOnMainSync{
                    clicked=activity.window.decorView.all().firstOrNull{
                        it.isShown && it.isClickable && it.contentDescription==label
                    }?.performClick()==true
                }
                clicked
            }
            await("worker and object linked to the finding"){
                var shown=false
                instrumentation.runOnMainSync{
                    val text=activity.window.decorView.all().filterIsInstance<TextView>().filter{it.isShown}
                        .map{it.text.toString()}.toList()
                    shown=text.any{it==defect.description} && text.any{it.contains(worker.name) && it.contains(project.name)}
                }
                shown
            }
            instrumentation.runOnMainSync{
                val photo=activity.window.decorView.all().filterIsInstance<TextView>()
                    .single{it.text=="Photos (0)" && it.isShown}
                assertTrue(photo.performClick())
            }
            await("add photo"){
                val dialog=instrumentation.uiAutomation.rootInActiveWindow
                val add=dialog?.findAccessibilityNodeInfosByText(Labels.text("en",33)).orEmpty()
                    .firstOrNull{it.text==Labels.text("en",33)}
                add?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)==true
            }
            val sources=SitePhotoSources.labels("en")
            await("camera, gallery, and Drive"){
                val dialog=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                sources.all{labelName->dialog.findAccessibilityNodeInfosByText(labelName).any{it.text==labelName}}
            }
            val cancel=Labels.text("en",14)
            val delete=Labels.text("en",34)
            fun clickDialogButton(root:android.view.accessibility.AccessibilityNodeInfo,
                                  buttonId:String,label:String):Boolean {
                val button=root.findAccessibilityNodeInfosByViewId("android:id/"+buttonId).firstOrNull()
                    ?: root.findAccessibilityNodeInfosByText(label)
                        .firstOrNull{node->node.isClickable && node.text?.toString()?.equals(label,ignoreCase=true)==true}
                return button?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)==true
            }
            // Wait for the activity to regain focus before opening a second modal.
            await("photo source chooser cancel"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                if(sources.none{root.findAccessibilityNodeInfosByText(it).isNotEmpty()})return@await false
                clickDialogButton(root,"button2",cancel)
            }
            val prompt=RecordDeleteLabels.get("en").confirm
            fun activityFocused():Boolean {
                var focused=false
                instrumentation.runOnMainSync{ focused=activity.window.decorView.hasWindowFocus() }
                return focused
            }
            fun confirmationRoot():android.view.accessibility.AccessibilityNodeInfo? {
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return null
                val message=root.findAccessibilityNodeInfosByText(defect.description)
                    .any{it.text?.contains(prompt)==true}
                return root.takeIf{message}
            }
            fun openConfirmation() {
                await("defects screen regains focus",::activityFocused)
                instrumentation.runOnMainSync{
                    val action=activity.window.decorView.all().filterIsInstance<TextView>()
                        .first{it.text==delete && it.isShown && it.isClickable}
                    assertTrue(action.performClick())
                }
                await("delete confirmation"){confirmationRoot()!=null}
            }
            fun tapConfirmation(buttonId:String,label:String) = await("confirmation action "+label) {
                val root=confirmationRoot() ?: return@await false
                clickDialogButton(root,buttonId,label)
            }
            openConfirmation()
            assertNotNull(dao.siteDefect(defect.id))
            tapConfirmation("button2",cancel)
            await("cancel closes confirmation",::activityFocused)
            assertNotNull(dao.siteDefect(defect.id))
            openConfirmation()
            tapConfirmation("button1",delete)
            await("only the chosen defect disappears"){dao.siteDefect(defect.id)==null}
            assertTrue(dao.projects().any{it.id==project.id})
            assertTrue(dao.workers().any{it.id==worker.id})
        }finally{
            instrumentation.runOnMainSync{activity.finish()}
            appDb.runInTransaction(Runnable{
                val sql=appDb.openHelper.writableDatabase
                dao.deleteSiteDefect(defect.id)
                sql.execSQL("DELETE FROM workers WHERE id=?",arrayOf(worker.id))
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
}
