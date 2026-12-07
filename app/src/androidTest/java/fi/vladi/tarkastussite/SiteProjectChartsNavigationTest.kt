package fi.vladi.tarkastussite

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.FinancialEntry
import fi.vladi.tarkastussite.data.Project
import fi.vladi.tarkastussite.data.SiteDatabase
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteProjectChartsNavigationTest {
    @Test fun homeLinksToProjectStatusWithoutShowingChartsOnHome() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val saved=prefs.all
        val savedGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        val client=Client(name="Project status test client")
        val project=Project(clientId=client.id,name="Project status test project")
        val entry=FinancialEntry(projectId=project.id,direction="expense",category="materials",
            date=LocalDate.now().toString(),description="Test material",counterparty="",reference="",
            currency="EUR",net="37.50",vat="0")
        val db=SiteDatabase.get(context)
        val dao=db.dao()
        var activity:MainActivity?=null
        try {
            dao.insertClient(client)
            dao.insertProject(project)
            dao.insertFinancial(entry)
            prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true)
                .putString("home_project",project.id).remove(SiteBiometric.PREFERENCE).commit()
            guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
            val launched=instrumentation.startActivitySync(Intent(context,MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            activity=launched
            val title=Labels.text("en",273)
            fun findButton(v:View):Button? {
                if(v is Button && v.text.toString()==title+" ›")return v
                if(v is ViewGroup)for(i in 0 until v.childCount)findButton(v.getChildAt(i))?.let{return it}
                return null
            }
            fun hasChart(v:View):Boolean = v is ProjectChartView ||
                (v is ViewGroup && (0 until v.childCount).any{hasChart(v.getChildAt(it))})
            fun activeText(node:AccessibilityNodeInfo?, text:String):Boolean {
                if(node==null)return false
                if(node.text?.toString()==text)return true
                return (0 until node.childCount).any{activeText(node.getChild(it),text)}
            }
            val deadline=SystemClock.elapsedRealtime()+15_000
            var opened=false
            while(!opened && SystemClock.elapsedRealtime()<deadline){
                instrumentation.runOnMainSync {
                    val decor=launched.window.decorView
                    val button=findButton(decor)
                    if(button!=null){
                        assertFalse("Charts belong in project status, not Home",hasChart(decor))
                        opened=button.performClick()
                    }
                }
                if(!opened)SystemClock.sleep(80)
            }
            assertTrue("The Home status action can be opened",opened)
            val dialogDeadline=SystemClock.elapsedRealtime()+10_000
            var projectVisible=false
            while(!projectVisible && SystemClock.elapsedRealtime()<dialogDeadline){
                val root=instrumentation.uiAutomation.rootInActiveWindow
                projectVisible=activeText(root,title) && activeText(root,project.name)
                if(!projectVisible)SystemClock.sleep(80)
            }
            assertTrue("The status dialog identifies the selected project",projectVisible)
        } finally {
            instrumentation.runOnMainSync{activity?.finish()}
            val sql=db.openHelper.writableDatabase
            sql.execSQL("DELETE FROM financial_entries WHERE id=?",arrayOf(entry.id))
            sql.execSQL("DELETE FROM projects WHERE id=?",arrayOf(project.id))
            sql.execSQL("DELETE FROM clients WHERE id=?",arrayOf(client.id))
            prefs.edit().apply {
                for(key in listOf("ui_language","home_project","onboarding_complete",SiteBiometric.PREFERENCE)){
                    when(val prior=saved[key]){
                        is String->putString(key,prior)
                        is Boolean->putBoolean(key,prior)
                        else->remove(key)
                    }
                }
            }.commit()
            guide.edit().apply {
                if(savedGuide==null)remove(SiteGuidePreference.DONT_SHOW)
                else putBoolean(SiteGuidePreference.DONT_SHOW,savedGuide)
            }.commit()
        }
    }
}
