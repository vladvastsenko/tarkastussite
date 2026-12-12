package fi.vladi.tarkastussite

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.DiaryEntry
import fi.vladi.tarkastussite.data.Project
import fi.vladi.tarkastussite.data.SiteDatabase
import fi.vladi.tarkastussite.data.SiteDefect
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SitePhotoReturnAndroidTest {
    @Test fun galleryAndFilesResultsReturnToTheSameDiaryAfterRecreation() = exercise(defectCamera=false)
    @Test fun cameraResultReturnsToTheSameDefectAfterRecreationFromCalendarLaunch() = exercise(defectCamera=true)

    private fun exercise(defectCamera:Boolean) {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=ctx.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=ctx.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val savedPrefs=prefs.all
        val savedGuide=guide.all
        val dao=SiteDatabase.get(ctx).dao()
        val client=Client(name="Photo return fixture client")
        val project=Project(clientId=client.id,name="Photo return fixture project")
        val diary=DiaryEntry(projectId=project.id,date="2026-12-11",notes="Photo return fixture diary")
        val defect=SiteDefect(projectId=project.id,date="2026-12-11",location="Fixture floor",description="Photo return fixture defect")
        val file=PhotoCapture.newFile(ctx)
        try {
            dao.insertClient(client)
            dao.insertProject(project)
            dao.insertDiary(diary)
            dao.saveSiteDefect(defect,false)
            val bitmap=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888)
            try {
                file.outputStream().use{assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it))}
            } finally { bitmap.recycle() }
            assertTrue(prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true)
                .remove("home_project").remove(SiteBiometric.PREFERENCE).commit())
            assertTrue(guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit())
            val intent=Intent(ctx,MainActivity::class.java)
            if(defectCamera)intent.putExtra("calendar_day","2026-12-11")
            val title=if(defectCamera)SiteDefectLabels.get("en").title else Labels.text("en",2)
            val row=if(defectCamera)defect.description else diary.notes
            ActivityScenario.launch<MainActivity>(intent).use { scenario ->
                await("open photo module") {
                    var clicked=false
                    scenario.onActivity { activity ->
                        clicked=activity.window.decorView.all().firstOrNull{
                            it.isShown && it.isClickable && it.contentDescription==title
                        }?.performClick()==true
                    }
                    clicked
                }
                awaitRow(scenario,row)
                repeat(if(defectCamera)1 else 2) { index ->
                    scenario.onActivity { activity ->
                        // Seed the pending request normally set by the source chooser. Deliver a
                        // fixture result through the real activity callback, without vendor UI.
                        if(defectCamera) {
                            activity.setPending("pendingSiteDefect",defect.id)
                            activity.setPending("pendingCameraName",file.name)
                            activity.setPending("pendingCameraTarget",PhotoCapture.DEFECT)
                        } else activity.setPending("pendingDiaryId",diary.id)
                    }
                    scenario.recreate()
                    scenario.onActivity { activity ->
                        if(defectCamera) {
                            activity.dispatchFixtureResult(PhotoCapture.REQUEST,Activity.RESULT_OK,null)
                        } else {
                            val result=Intent().setData(PhotoCapture.uri(ctx,file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            // Gallery and system Files deliver the same request code and result.
                            activity.dispatchFixtureResult(101,Activity.RESULT_OK,result)
                        }
                    }
                    await("photo attached to the original row") {
                        if(defectCamera)dao.siteDefectPhotos().count{it.defectId==defect.id}==1
                        else dao.photos().count{it.diaryId==diary.id}==index+1
                    }
                    awaitRow(scenario,row)
                }
                if(defectCamera)assertFalse(file.exists())
            }
            if(defectCamera)assertTrue(dao.photos().none{it.diaryId==diary.id})
            else assertTrue(dao.siteDefectPhotos().none{it.defectId==defect.id})
        } finally {
            PhotoCapture.cleanup(ctx,file)
            dao.deleteSiteDefect(defect.id)
            dao.deleteDiaryRecord(diary.id)
            dao.deleteProject(project.id)
            dao.deleteClient(client.id)
            // Tests use these two dedicated preferences; preserve all existing values.
            prefs.edit().apply {
                for(key in listOf("ui_language","onboarding_complete","home_project",SiteBiometric.PREFERENCE)) {
                    when(val prior=savedPrefs[key]){
                        is String->putString(key,prior)
                        is Boolean->putBoolean(key,prior)
                        else->remove(key)
                    }
                }
            }.commit()
            guide.edit().apply {
                val prior=savedGuide[SiteGuidePreference.DONT_SHOW] as? Boolean
                if(prior==null)remove(SiteGuidePreference.DONT_SHOW) else putBoolean(SiteGuidePreference.DONT_SHOW,prior)
            }.commit()
        }
    }

    private fun MainActivity.dispatchFixtureResult(request:Int,result:Int,data:Intent?) {
        MainActivity::class.java.getDeclaredMethod(
            "onActivityResult",Int::class.javaPrimitiveType,Int::class.javaPrimitiveType,Intent::class.java
        ).apply{isAccessible=true}.invoke(this,request,result,data)
    }

    private fun MainActivity.setPending(name:String,value:Any) {
        MainActivity::class.java.getDeclaredField(name).apply{isAccessible=true}.set(this,value)
    }

    private fun awaitRow(scenario:ActivityScenario<MainActivity>,row:String) = await("same record module after external photo return") {
        var visible=false
        scenario.onActivity { activity ->
            visible=activity.window.decorView.all().filterIsInstance<TextView>().any{
                it.isShown && it.text.contains(row)
            }
        }
        visible
    }

    private fun View.all():Sequence<View> = sequence {
        yield(this@all)
        val group=this@all as? ViewGroup ?: return@sequence
        for(i in 0 until group.childCount)yieldAll(group.getChildAt(i).all())
    }

    private fun await(reason:String,ready:()->Boolean) {
        val deadline=SystemClock.elapsedRealtime()+12_000L
        while(SystemClock.elapsedRealtime()<deadline){
            if(ready())return
            SystemClock.sleep(80)
        }
        fail(reason)
    }
}
