package fi.vladi.tarkastussite

import android.app.Activity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.SiteDatabase
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteReviewFlowTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val ctx get()=instrumentation.targetContext

    private fun <T> waitFor(action:()->T?):T {
        repeat(150){
            var value:T?=null
            instrumentation.runOnMainSync{value=action()}
            value?.let{return it}
            Thread.sleep(100)
        }
        error("Review screen did not show the expected state")
    }
    private fun active(which:Class<out Activity>):Activity? =
        ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
            .firstOrNull{which.isInstance(it)}
    private fun view(tag:String,which:Class<out Activity> = SiteReviewActivity::class.java):View? =
        active(which)?.window?.decorView?.findViewWithTag(tag)
    private fun click(tag:String,which:Class<out Activity> = SiteReviewActivity::class.java) {
        waitFor { (view(tag,which) as? Button)?.takeIf{it.isEnabled}?.performClick()?.takeIf{it} }
    }
    private fun enter(code:String) {
        waitFor { (view("site-review-code") as? EditText)?.let{it.setText(code);true} }
        click("site-review-activate")
    }
    private fun notes(value:String) {
        waitFor { (view("site-review-current-notes") as? TextView)?.text?.toString()?.takeIf{it==value} }
    }
    private fun status(value:String?=null) {
        waitFor { (view("site-review-status") as? TextView)?.text?.toString()?.takeIf{value==null || it==value} }
    }

    @Test fun launchFromWelcomeRejectThenUseAndExitWithoutTouchingRealData() {
        assumeTrue(BuildConfig.SITE_REVIEW_CODE_SHA256.isNotEmpty())
        assertFalse(BuildConfig.SITE_CHECKOUT)
        assertFalse(BuildConfig.SITE_ADS_ENABLED)
        val prefs=ctx.getSharedPreferences("site_settings",0)
        val before=prefs.all.toMap()
        val beforeGrants=ctx.contentResolver.persistedUriPermissions.map{it.uri}.toSet()
        val db=SiteDatabase.get(ctx).dao()
        val sentinel=Client(name="Ordinary client sentinel")
        db.insertClient(sentinel)
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                click("site-review-entry",MainActivity::class.java)
                enter("WRNG".repeat(6))
                status(SiteReviewLabels.get("en").invalid)
                assertFalse(waitFor{view("site-review-code")?.let{view("site-review-current-notes")!=null}})
                enter("TEST".repeat(6))
                notes(SiteReviewLabels.get("en").sample)
                click("site-review-local-save");status(BackupLabels.saved("en"))
                click("site-review-local-restore");status(Labels.text("en",264))
                click("site-review-private-save");status(BackupLabels.saved("en")+" · 1")
                click("site-review-private-restore");status(Labels.text("en",264))
                click("site-review-shared-publish");status()
                waitFor{(view("site-review-shared-open") as? Button)?.isEnabled?.takeIf{it}}
                click("site-review-exit")
                waitFor{view("site-review-entry",MainActivity::class.java)}
                assertEquals(before,prefs.all.toMap())
                assertEquals(beforeGrants,ctx.contentResolver.persistedUriPermissions.map{it.uri}.toSet())
                assertTrue(db.clients().any{entry->entry.id==sentinel.id})
                click("site-review-entry",MainActivity::class.java)
                waitFor{view("site-review-code")}
                click("site-review-exit")
            }
        }finally{db.deleteClient(sentinel.id)}
    }

    @Test fun syntheticEditsRoundTripThroughRealBackupsAndSharedPdf() {
        val sample=SiteReviewLabels.get("en").sample
        SiteReviewSession(ctx,"en",sample).use{session->
            assertEquals(sample,session.sampleNotes())
            session.localSave()
            session.editNotes("Sample edited after local snapshot")
            assertEquals(sample,session.localRestore())
            session.editNotes("Sample saved to simulated private folder")
            assertEquals(1,session.privateSave())
            session.editNotes("Sample overwritten")
            assertEquals("Sample saved to simulated private folder",session.privateRestore())
            assertTrue(session.sharedNames().isEmpty())
            val sharedName=session.publishShared()
            assertEquals(listOf(sharedName),session.sharedNames())
            val shown=session.sharedPdf(sharedName)
            assertEquals("%PDF-",shown.inputStream().use{input->ByteArray(5).also{java.io.DataInputStream(input).readFully(it)}}.toString(Charsets.US_ASCII))
        }
    }

    @Test fun labelsCoverAllSiteLanguages() { assertTrue(SiteReviewLabels.complete()) }
}
