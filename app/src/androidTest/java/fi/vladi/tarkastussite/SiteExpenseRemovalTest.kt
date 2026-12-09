package fi.vladi.tarkastussite

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.FinancialEntry
import fi.vladi.tarkastussite.data.Project
import fi.vladi.tarkastussite.data.ReceiptImage
import fi.vladi.tarkastussite.data.SiteDatabase
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteExpenseRemovalTest {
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
        fail("Missing Site expense state: "+what)
    }
    private fun onMain(block:()->Boolean):Boolean {
        var result=false
        instrumentation.runOnMainSync{result=block()}
        return result
    }

    @Test fun expenseListDeletionCanBeCancelledAndOnlyRemovesConfirmedExpenseAndReceipt(){
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val previous=prefs.all
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        val db=SiteDatabase.get(context);val dao=db.dao()
        val client=Client(name="Expense test client")
        val project=Project(clientId=client.id,name="Expense test project")
        val expense=FinancialEntry(projectId=project.id,direction="expense",category="other",date=LocalDate.now().toString(),
            description="Expense to remove",counterparty="",reference="",currency="EUR",net="12",vat="0")
        val other=expense.copy(id=java.util.UUID.randomUUID().toString(),description="Expense to retain",net="5")
        val receipt=ReceiptImage(entryId=expense.id,jpeg=byteArrayOf(1))
        val keptReceipt=ReceiptImage(entryId=other.id,jpeg=byteArrayOf(2))
        dao.insertClient(client);dao.insertProject(project);dao.insertFinancial(expense);dao.insertFinancial(other)
        dao.insertReceipt(receipt);dao.insertReceipt(keptReceipt)
        prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true)
            .putString("home_project",project.id).remove(SiteBiometric.PREFERENCE).commit()
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try{
            await("open the regular Site finances module without an expense card in Today"){
                onMain{
                    val root=activity.window.decorView
                    val finance=Labels.text("en",128)
                    val module=root.all().firstOrNull{it.isShown && it.isClickable && it.contentDescription==finance}
                        ?: return@onMain false
                    val copy=DashboardExpenseLabels.get("en")
                    assertFalse(root.all().filterIsInstance<TextView>().any{
                        it.text.toString().startsWith(Labels.text("en",130)+" · ") || it.text.toString().startsWith(copy.today)
                    })
                    module.performClick()
                }
            }
            val delete=Labels.text("en",34)
            val cancel=Labels.text("en",14)
            val description=delete+" · "+expense.description
            val copy=RecordDeleteLabels.get("en")
            fun confirmationRoot():AccessibilityNodeInfo? {
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return null
                val message=root.findAccessibilityNodeInfosByText(expense.description)
                    .any{it.text?.contains(copy.confirm)==true && it.text?.contains(copy.attachments)==true}
                return root.takeIf{message}
            }
            fun openConfirmation(){
                await("expense delete button"){
                    onMain{
                        if(!activity.window.decorView.hasWindowFocus())false
                        else activity.window.decorView.all().firstOrNull{
                            it.isShown && it.isClickable && it.contentDescription==description
                        }?.performClick()==true
                    }
                }
                await("confirmation names the expense and warns about attachments"){confirmationRoot()!=null}
            }
            fun tapConfirmation(buttonId:String,label:String){
                await("confirmation action "+label){
                    val root=confirmationRoot() ?: return@await false
                    val button=root.findAccessibilityNodeInfosByViewId("android:id/"+buttonId).firstOrNull()
                        ?: root.findAccessibilityNodeInfosByText(label)
                            .firstOrNull{node->node.isClickable && node.text?.toString()?.equals(label,ignoreCase=true)==true}
                    button?.performAction(AccessibilityNodeInfo.ACTION_CLICK)==true
                }
            }
            openConfirmation()
            tapConfirmation("button2",cancel)
            await("cancel returns to finance list"){onMain{activity.window.decorView.hasWindowFocus()}}
            assertTrue(dao.financialEntries().any{it.id==expense.id})
            assertNotNull(dao.receiptBytes(receipt.id))
            openConfirmation()
            tapConfirmation("button1",delete)
            val retainedNet=Labels.text("en",130)+": "+EstimateMath.money(java.math.BigDecimal("5"),"EUR")
            await("expense and its contribution removed from list"){
                onMain{
                    val views=activity.window.decorView.all().toList()
                    views.any{it is TextView && it.text==retainedNet} && views.none{it.contentDescription==description}
                }
            }
            assertFalse(dao.financialEntries().any{it.id==expense.id})
            assertNull(dao.receiptBytes(receipt.id))
            assertTrue(dao.financialEntries().any{it.id==other.id})
            assertArrayEquals(byteArrayOf(2),dao.receiptBytes(keptReceipt.id))
        }finally{
            instrumentation.runOnMainSync{activity.finish()}
            db.runInTransaction(Runnable{
                dao.deleteFinancialRecord(expense.id);dao.deleteFinancialRecord(other.id)
                val sql=db.openHelper.writableDatabase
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
