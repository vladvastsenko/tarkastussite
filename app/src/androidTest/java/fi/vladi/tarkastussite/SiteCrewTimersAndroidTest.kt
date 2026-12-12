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
import fi.vladi.tarkastussite.data.ProjectArea
import fi.vladi.tarkastussite.data.SiteDatabase
import fi.vladi.tarkastussite.data.Worker
import fi.vladi.tarkastussite.data.SiteTask
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteCrewTimersAndroidTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private fun await(what:String,ready:()->Boolean) {
        val deadline=SystemClock.elapsedRealtime()+12_000L
        while(SystemClock.elapsedRealtime()<deadline){
            if(ready())return
            SystemClock.sleep(80)
        }
        fail("Missing Site crew state: "+what)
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

    @Test fun startsTwoFromHomeChangesOneTaskAndStopsThatWorkerIndependently(){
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
        val secondName="Today worker B " + java.util.UUID.randomUUID().toString().take(8)
        val lateName="Today late arrival " + java.util.UUID.randomUUID().toString().take(8)
        lateinit var second:Worker
        val ids=mutableSetOf(first.id)
        val day=LocalDate.now().toString()
        val area=ProjectArea(projectId=project.id,name="Entrance A")
        val task=SiteTask(projectId=project.id,title="Crew task fixture",startDate=day,endDate=day)
        val original=CrewTimerStore.read(context)
        dao.insertClient(client);dao.insertProject(unrelated);dao.insertProject(project)
        dao.insertWorker(first);dao.saveProjectArea(area,false)
        dao.saveTaskInArea(task,false,emptyList(),emptyList(),area.id)
        prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true)
            .putString("home_project",project.id).remove(SiteBiometric.PREFERENCE).commit()
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try{
            fun clickTile(tag:String):Boolean=onMain{
                val root=activity.window.decorView
                root.hasWindowFocus() && root.findViewWithTag<View>(tag)?.performClick()==true
            }
            fun tap(caption:String)=await(caption){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                click(root,caption)
            }
            fun typeName(value:String)=await("enter worker name: "+value){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                fun nameField(node:AccessibilityNodeInfo):AccessibilityNodeInfo? {
                    if(node.isEditable && node.contentDescription?.toString()==Labels.text("en",330))return node
                    for(i in 0 until node.childCount)node.getChild(i)?.let{child->nameField(child)?.let{return it}}
                    return null
                }
                val field=nameField(root) ?: return@await false
                field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,android.os.Bundle().apply{
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value)
                })
            }
            fun rewind(workerId:String?){
                val state=CrewTimerStore.read(context)
                val now=ShiftTimerStore.clock(context)
                val shifted=state.members.map{member->
                    val timer=member.timer
                    if(timer.workerId !in ids || (workerId!=null && timer.workerId!=workerId))member
                    else member.copy(timer=timer.copy(
                        startWall=if(workerId==null)timer.startWall-180_000 else timer.startWall,
                        anchorWall=now.wall-180_000,boot=-1
                    ))
                }
                CrewTimerStore.save(context,CrewTimer(shifted),state)
            }
            await("group timer action on the main screen"){clickTile("site-crew-start")}
            val workers=Labels.text("en",43)
            val save=Labels.text("en",13)
            tap(workers+" (0)")
            tap(first.name)
            tap(save)
            tap(Labels.text("en",327))
            typeName(secondName)
            tap(save)
            assertFalse(dao.workers().any{it.name==secondName})
            tap("Project area: Whole project")
            tap(area.name)
            await("start enabled with both people"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                val caption=root.findAccessibilityNodeInfosByText(workers+" (2)").any{
                    it.text?.contains(first.name)==true && it.text?.contains(secondName)==true
                }
                caption && click(root,TimerLabels.text("en",1))
            }
            await("the manually entered worker is now in the directory"){
                val created=dao.workers().singleOrNull{it.name==secondName} ?: return@await false
                second=created
                ids.add(created.id)
                true
            }
            await("both selected timers started on the active project"){
                val group=CrewTimerStore.read(context).members.filter{it.timer.workerId in ids}
                group.size==2 && group.all{it.timer.projectId==project.id && it.timer.areaId==area.id && !it.timer.stopped}
            }
            fun summaryContains(value:String)=onMain {
                val root=activity.window.decorView
                val summary=root.findViewWithTag<android.widget.TextView>("site-crew-summary")
                summary?.text?.contains(value)==true &&
                    root.findViewWithTag<View>("site-crew-stop-"+first.id)==null &&
                    root.findViewWithTag<View>("site-crew-stop-all")==null
            }
            fun todayCount(expected:Int)=onMain {
                activity.window.decorView.findViewWithTag<View>("site-home-add-workers")
                    ?.contentDescription?.toString()?.contains(" · $expected · ")==true
            }
            await("Today counts both timers immediately, before any shift is saved"){todayCount(2)}
            assertFalse(dao.shifts().any{it.workerId in ids})
            await("Home contains only the compact crew summary"){summaryContains("Running: 2")}
            await("open crew list"){clickTile("site-crew-summary")}
            await("stop-all asks before stopping"){clickTile("site-crew-stop-all")}
            tap(Labels.text("en",14))
            assertTrue(CrewTimerStore.read(context).members.filter{it.timer.workerId in ids}.all{!it.timer.stopped})
            await("pause the second worker"){clickTile("site-crew-pause-"+second.id)}
            await("pause is persisted"){CrewTimerStore.read(context).members.any{it.timer.workerId==second.id && it.timer.paused}}
            instrumentation.runOnMainSync{(activity as MainActivity).onBackPressedDispatcher.onBackPressed()}
            await("Home shows running and paused counts"){summaryContains("Running: 1 · Paused: 1")}
            await("Today still counts a worker taking a break"){todayCount(2)}
            await("reopen crew list"){clickTile("site-crew-summary")}
            val beforeLateArrival=CrewTimerStore.read(context)
            await("open manual entry directly in the current crew"){clickTile("site-crew-add-worker")}
            typeName(lateName)
            tap(save)
            assertFalse(dao.workers().any{it.name==lateName})
            tap(Labels.text("en",14))
            assertEquals(beforeLateArrival,CrewTimerStore.read(context))
            assertFalse(dao.workers().any{it.name==lateName})

            await("reopen the current crew's manual entry"){clickTile("site-crew-add-worker")}
            typeName(lateName)
            tap(save)
            val lateStart=System.currentTimeMillis()
            tap(TimerLabels.text("en",1))
            var lateId=""
            await("the late arrival is now in the workers directory"){
                lateId=dao.workers().singleOrNull{it.name==lateName}?.id.orEmpty()
                lateId.isNotBlank()
            }
            ids.add(lateId)
            await("late arrival starts now in the existing project and area without changing the others"){
                val state=CrewTimerStore.read(context)
                val late=state.members.singleOrNull{it.timer.workerId==lateId} ?: return@await false
                late.timer.projectId==project.id && late.timer.areaId==area.id &&
                    late.timer.startWall>=lateStart && !late.timer.stopped && !late.timer.paused &&
                    state.members.filterNot{it.timer.workerId==lateId}==beforeLateArrival.members
            }
            await("resume second worker"){clickTile("site-crew-pause-"+second.id)}
            await("resume is persisted"){CrewTimerStore.read(context).members.any{it.timer.workerId==second.id && !it.timer.paused}}
            // Advance the persisted wall-clock anchors without sleeping through a real shift.
            rewind(null)
            await("change one person's task"){clickTile("site-crew-task-"+first.id)}
            tap(task.title)
            await("new task selected for the first timer"){
                CrewTimerStore.read(context).members.any{it.timer.workerId==first.id && it.task?.id==task.id}
            }
            rewind(first.id)
            await("stop only the first worker"){clickTile("site-crew-stop-"+first.id)}
            await("the first shift is recorded and the second still running"){
                dao.shifts().any{it.workerId==first.id} &&
                    CrewTimerStore.read(context).members.any{it.timer.workerId==second.id && !it.timer.stopped}
            }
            assertFalse(dao.shifts().any{it.workerId==second.id})
            val shift=dao.shifts().single{it.workerId==first.id}
            assertEquals(area.id,dao.workShiftAreas().single{it.shiftId==shift.id}.areaId)
            val portions=dao.shiftTaskTimes().filter{it.shiftId==shift.id}
            assertEquals(setOf(null,task.id),portions.map{it.taskId}.toSet())
            assertEquals(WorkTime.minutes(shift),portions.sumOf{it.minutes})
            await("return to Home after the shift is saved"){
                if(todayCount(3)) true else { clickTile("site-crew-home"); false }
            }
            // The database row can become visible before refresh clears the UI busy flag.
            // A consumed click does not prove that the Home tile navigated.
            await("open work time after registering a shift"){
                onMain{
                    val root=activity.window.decorView
                    if(root.findViewWithTag<View>("site-time-export-excel")!=null) true
                    else {
                        if(root.hasWindowFocus()) (root.findViewWithTag<View>("site-home-work-time")
                            ?: root.findViewWithTag<View>("site-crew-home"))?.performClick()
                        false
                    }
                }
            }
            await("Excel export is named rather than shown as a file extension"){
                onMain{
                    val view=activity.window.decorView.findViewWithTag<android.widget.TextView>("site-time-export-excel")
                    view?.isShown==true && view.text.toString()=="Export to Excel"
                }
            }
            await("work time overview shows names without shift details"){
                onMain{
                    val root=activity.window.decorView
                    root.findViewWithTag<android.widget.TextView>("site-time-worker-"+first.id)?.text?.toString()==first.name &&
                        root.findViewWithTag<android.widget.TextView>("site-time-worker-"+second.id)?.text?.toString()==second.name &&
                        root.findViewWithTag<View>("site-time-shift-"+shift.id)==null &&
                        root.findViewWithTag<View>("site-time-worker-total")==null
                }
            }
            await("open only the first worker's statistics"){clickTile("site-time-worker-"+first.id)}
            await("first worker shows the recorded day, total, and editable shift"){
                onMain{
                    val root=activity.window.decorView
                    val expected=WorkTime.formatDuration(requireNotNull(WorkTime.minutes(shift)).toLong())
                    root.findViewWithTag<android.widget.TextView>("site-time-worker-total")?.text?.toString()==Labels.text("en",50)+": "+expected &&
                        root.findViewWithTag<android.widget.TextView>("site-time-worker-day-"+shift.date)?.text?.toString()==shift.date+" · "+expected &&
                        root.findViewWithTag<View>("site-time-shift-"+shift.id)!=null
                }
            }
            await("recorded shift remains clickable"){clickTile("site-time-shift-"+shift.id)}
            tap(Labels.text("en",14))
            instrumentation.runOnMainSync{(activity as MainActivity).onBackPressedDispatcher.onBackPressed()}
            await("system Back restores the worker list"){onMain{
                val root=activity.window.decorView
                root.findViewWithTag<View>("site-time-worker-"+second.id)!=null &&
                    root.findViewWithTag<View>("site-time-shift-"+shift.id)==null
            }}
            await("open the second worker's statistics"){clickTile("site-time-worker-"+second.id)}
            await("running timer is not included in the second worker's saved shifts"){
                onMain{
                    val root=activity.window.decorView
                    root.findViewWithTag<android.widget.TextView>("site-time-worker-total")?.text?.toString()==Labels.text("en",50)+": 0:00" &&
                        root.findViewWithTag<View>("site-time-shift-"+shift.id)==null
                }
            }
        }finally{
            instrumentation.runOnMainSync{activity.finish()}
            CrewTimerStore.save(context,original,CrewTimerStore.read(context))
            db.runInTransaction(Runnable{
                ids.addAll(dao.workers().filter{it.name==secondName || it.name==lateName}.map{it.id})
                dao.shifts().filter{it.workerId in ids}.forEach{dao.deleteShift(it.id)}
                dao.deleteTaskRecord(task.id)
                dao.deleteProjectArea(area.id)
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

    @Test fun stopAllKeepsOverlappingDraftAndReviewSavesOnlyAfterCorrection(){
        assertTrue(CrewDraftLabels.complete())
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("site_settings",Context.MODE_PRIVATE)
        val guide=context.getSharedPreferences(SiteGuidePreference.PREFS,Context.MODE_PRIVATE)
        val previous=prefs.all
        val oldGuide=guide.all[SiteGuidePreference.DONT_SHOW] as? Boolean
        val db=SiteDatabase.get(context);val dao=db.dao()
        val client=Client(name="Pending shift test client")
        val project=Project(clientId=client.id,name="Pending shift test project")
        val area=ProjectArea(projectId=project.id,name="Pending shift test area")
        val a=Worker(name="Pending shift test worker A")
        val b=Worker(name="Pending shift test worker B")
        val workerIds=setOf(a.id,b.id)
        val original=CrewTimerStore.read(context)
        val now=ShiftTimerStore.clock(context)
        val started=now.wall-124L*60_000L
        val startAtUtc=java.time.Instant.ofEpochMilli(started).atOffset(java.time.ZoneOffset.UTC)
        // Keep the synthetic work and edited clock times on the same local date.
        val zone=java.time.ZoneOffset.ofHours(10-startAtUtc.hour)
        val taskDay=startAtUtc.withOffsetSameInstant(zone).toLocalDate().toString()
        val task=SiteTask(projectId=project.id,title="Pending shift task fixture",startDate=taskDay,endDate=taskDay)
        val timed=original.start(listOf(a.id,b.id),project.id,CrewTask(task.id,task.title),
            ShiftTimer.Clock(started,0,-1),zone,area.id)
        val pendingTimer=timed.members.single{it.timer.workerId==a.id}.timer
        val cleanTimer=timed.members.single{it.timer.workerId==b.id}.timer
        val initial=requireNotNull(pendingTimer.transition(now,pause=false,stop=true).proposal())
        val conflict=initial.copy(id=java.util.UUID.randomUUID().toString(),
            endMinute=initial.startMinute+15,breakMinutes=0,overnight=false,notes="Existing shift must not change")
        val correctedStart=initial.startMinute+20
        dao.insertClient(client);dao.insertProject(project);dao.insertWorker(a);dao.insertWorker(b)
        dao.saveProjectArea(area,false)
        dao.saveTaskInArea(task,false,emptyList(),emptyList(),area.id)
        dao.saveShift(conflict,false)
        CrewTimerStore.save(context,timed,original)
        prefs.edit().putString("ui_language","en").putBoolean("onboarding_complete",true)
            .putString("home_project",project.id).remove(SiteBiometric.PREFERENCE).commit()
        guide.edit().putBoolean(SiteGuidePreference.DONT_SHOW,true).commit()
        val activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try{
            fun clickTile(tag:String):Boolean=onMain{
                val root=activity.window.decorView
                root.hasWindowFocus() && root.findViewWithTag<View>(tag)?.performClick()==true
            }
            fun tap(caption:String)=await(caption){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                click(root,caption)
            }
            await("open two running workers"){clickTile("site-crew-summary")}
            await("stop both workers"){clickTile("site-crew-stop-all")}
            tap(CrewTimerLabels.get("en").stopAll)
            await("only the unblocked shift commits"){
                dao.shiftById(cleanTimer.id)!=null && dao.shiftById(pendingTimer.id)==null &&
                    CrewTimerStore.read(context).members.any{it.timer.id==pendingTimer.id && it.timer.stopped}
            }
            await("one stopped draft explicitly identifies overlap"){
                onMain{
                    val root=activity.window.decorView
                    root.findViewWithTag<android.widget.TextView>("site-crew-pending-"+a.id)?.text?.toString()==
                        CrewDraftLabels.get("en").pending &&
                        root.findViewWithTag<View>("site-crew-overlap-"+a.id)!=null &&
                        root.findViewWithTag<View>("site-crew-pending-"+b.id)==null
                }
            }
            val pending=CrewTimerStore.read(context).members.single{it.timer.id==pendingTimer.id}
            await("discard is explicit and can be canceled"){clickTile("site-crew-discard-draft-"+a.id)}
            tap(Labels.text("en",14))
            assertTrue(CrewTimerStore.read(context).members.contains(pending))
            await("open the stopped draft for correction"){clickTile("site-crew-review-"+a.id)}
            val save=Labels.text("en",13)
            tap(save)
            assertNull(dao.shiftById(pendingTimer.id))
            assertEquals(conflict,dao.shiftById(conflict.id))
            await("edit the draft start time without editing the saved row"){
                val root=instrumentation.uiAutomation.rootInActiveWindow ?: return@await false
                fun byCaption(node:AccessibilityNodeInfo):AccessibilityNodeInfo? {
                    if(node.isEditable && node.contentDescription?.toString()==Labels.text("en",46))return node
                    for(i in 0 until node.childCount)node.getChild(i)?.let{child->byCaption(child)?.let{return it}}
                    return null
                }
                (byCaption(root) ?: return@await false).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,android.os.Bundle().apply{
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,WorkTime.formatTime(correctedStart))
                })
            }
            tap(save)
            await("corrected draft commits once and timer disappears"){
                dao.shiftById(pendingTimer.id)?.startMinute==correctedStart &&
                    CrewTimerStore.read(context).members.none{it.timer.id==pendingTimer.id}
            }
            val fixed=requireNotNull(dao.shiftById(pendingTimer.id))
            assertEquals(a.id,fixed.workerId)
            assertEquals(project.id,fixed.projectId)
            assertEquals(area.id,dao.workShiftAreas().single{it.shiftId==fixed.id}.areaId)
            assertEquals(task.id,dao.shiftTaskTimesForShift(fixed.id).single().taskId)
            assertEquals(WorkTime.minutes(fixed),dao.shiftTaskTimesForShift(fixed.id).single().minutes)
            assertEquals(conflict,dao.shiftById(conflict.id))
            assertEquals(3,dao.shifts().count{it.workerId in workerIds})
        } finally {
            instrumentation.runOnMainSync{activity.finish()}
            instrumentation.waitForIdleSync()
            val active=CrewTimerStore.read(context)
            CrewTimerStore.save(context,active.copy(members=active.members.filterNot{it.timer.workerId in workerIds}),active)
            db.runInTransaction(Runnable{
                dao.shifts().filter{it.workerId in workerIds}.forEach{dao.deleteShift(it.id)}
                dao.deleteTaskRecord(task.id)
                dao.deleteProjectArea(area.id)
                val sql=db.openHelper.writableDatabase
                for(id in workerIds)sql.execSQL("DELETE FROM workers WHERE id=?",arrayOf(id))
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
