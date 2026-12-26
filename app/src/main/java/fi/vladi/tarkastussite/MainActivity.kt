package fi.vladi.tarkastussite

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.WindowInsets
import android.widget.*
import fi.vladi.tarkastussite.data.*
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.Executors

class MainActivity : androidx.fragment.app.FragmentActivity() {
    private val appLock = SiteLockSession()
    private var automaticUnlockOffered = false
    private var credentialSuccess: (() -> Unit)? = null
    private val pendingLockedResults = mutableListOf<Triple<Int, Int, Intent?>>()
    private var sharedFolderPickerAuthorization: String? = null

    private fun locked() = appLock.locked(prefs.getBoolean(SiteBiometric.PREFERENCE, false))

    private fun startUnlockedSite() {
        render()
        if(welcomeVisible && !firstWelcome){
            welcomeHandler.removeCallbacks(finishGreeting)
            welcomeHandler.postDelayed(finishGreeting,(welcomeDeadline-android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0))
        }
        refresh()
        val results=pendingLockedResults.toList()
        pendingLockedResults.clear()
        results.forEach{(request,result,data)->handleActivityResult(request,result,data)}
    }

    private fun unlockSite() {
        if(isFinishing || isDestroyed || !locked())return
        appLock.authenticated()
        startUnlockedSite()
        resumeSite()
    }

    private fun tryBiometricUnlock() {
        if(!locked() || credentialSuccess!=null)return
        val copy=SiteBiometricLabels.get(language)
        SiteBiometric.prompt(this,copy,::unlockSite) {
            if(!isFinishing && !isDestroyed && locked() && credentialSuccess==null)
                Toast.makeText(this,copy.notConfirmed,Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderAppLock() {
        val copy=SiteBiometricLabels.get(language)
        root.addView(label(copy.title,23f).apply{tag=SiteBiometric.LOCK_HEADING_TAG})
        if(SiteBiometric.available(this))root.addView(button(copy.unlock,::tryBiometricUnlock))
        else root.addView(label(copy.unavailable,14f))
        if(SiteBiometric.hasDeviceCredential(this))root.addView(button(copy.deviceCredential) {
            requestSiteCredential(copy,::unlockSite)
        })
    }

    private fun requestSiteCredential(copy:SiteBiometricCopy,onSuccess:()->Unit) {
        if(credentialSuccess!=null)return
        credentialSuccess=onSuccess
        if(!SiteBiometric.requestDeviceCredential(this,copy.verify)){
            credentialSuccess=null
            Toast.makeText(this,copy.notConfirmed,Toast.LENGTH_SHORT).show()
        }
    }

    private fun biometricSettings() {
        val copy=SiteBiometricLabels.get(language)
        body.addView(label(copy.title,20f))
        body.addView(label(copy.description,14f))
        body.addView(android.widget.Switch(this).apply{
            text=copy.title
            SiteSuiteStyle.text(this,16f);minimumHeight=dp(SiteSuiteStyle.TOUCH)
            setPaddingRelative(dp(8),dp(6),dp(8),dp(6))
            isChecked=prefs.getBoolean(SiteBiometric.PREFERENCE,false)
            setOnCheckedChangeListener{_,requested->
                if(!requested){
                    render()
                    val disable: () -> Unit = {
                        if(!isFinishing && !isDestroyed){
                            prefs.edit().remove(SiteBiometric.PREFERENCE).apply()
                            render()
                        }
                    }
                    if(SiteBiometric.available(this@MainActivity)){
                        SiteBiometric.prompt(this@MainActivity,copy,disable){
                            if(!isFinishing && !isDestroyed)
                                Toast.makeText(this@MainActivity,copy.notConfirmed,Toast.LENGTH_SHORT).show()
                        }
                    }else if(SiteBiometric.hasDeviceCredential(this@MainActivity)){
                        requestSiteCredential(copy,disable)
                    }else Toast.makeText(this@MainActivity,copy.unavailable,Toast.LENGTH_LONG).show()
                }else if(!SiteBiometric.available(this@MainActivity)){
                    Toast.makeText(this@MainActivity,copy.unavailable,Toast.LENGTH_LONG).show()
                    render()
                }else{
                    // Replace the optimistic switch immediately; it stays off unless Android authenticates.
                    render()
                    SiteBiometric.prompt(this@MainActivity,copy,{
                        if(!isFinishing && !isDestroyed){
                            appLock.authenticated()
                            prefs.edit().putBoolean(SiteBiometric.PREFERENCE,true).apply()
                            render()
                        }
                    },{
                        if(!isFinishing && !isDestroyed)
                            Toast.makeText(this@MainActivity,copy.notConfirmed,Toast.LENGTH_SHORT).show()
                    })
                }
            }
        })
    }

    private val internetDelegate: Lazy<SiteValidatedInternet> = lazy {
        SiteValidatedInternet(this) { online ->
            if(!isFinishing && !isDestroyed && !locked()){
                showOrHideOfflineGate()
                if(online && premiumForeground){
                    refreshPremium()
                    if(::root.isInitialized && screen!=3 && adsDelegate.isInitialized())ads.attach(root,siteAdsAllowed())
                } else if(!online) {
                    cancelReportInterstitial()
                    if(adsDelegate.isInitialized()) ads.detach()
                }
                if(::root.isInitialized && premiumForeground && !busy && !welcomeVisible &&
                    screen==3 && !personalSettingsOpen && !pdfLayoutOpen && activeGuestTrialNow()) render()
            }
        }
    }
    private val internet: SiteValidatedInternet by internetDelegate
    private val offlineHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private var offlineDialog:AlertDialog?=null
    private var offlineHome = false
    private val workDialogs = mutableSetOf<AlertDialog>()
    private val offlineTick=object:Runnable{
        override fun run(){
            if(!premiumForeground || isFinishing || isDestroyed)return
            showOrHideOfflineGate()
            refreshPaidPremiumBadge()
            offlineHandler.postDelayed(this,15_000L)
        }
    }
    private fun hasSiteOfflineEntitlement():Boolean =
        siteOfflineEntitled(premium.developerFree(),premium.offlinePremium(),activeGuestTrialNow())
    private fun workRestricted():Boolean=premium.enabled && !internet.online && !hasSiteOfflineEntitlement()
    private fun interceptOfflineWork():Boolean {
        if(firstWelcome || locked() || !workRestricted())return false
        showOrHideOfflineGate()
        return true
    }
    private fun workDialog():AlertDialog.Builder=object:AlertDialog.Builder(this) {
        override fun create():AlertDialog {
            val dialog=super.create()
            val window=dialog.window
            val callback=window?.callback
            workDialogs.removeAll{!it.isShowing}
            workDialogs.add(dialog)
            if(window!=null && callback!=null)window.callback=object:android.view.Window.Callback by callback{
                override fun dispatchTouchEvent(event:android.view.MotionEvent):Boolean =
                    interceptOfflineWork() || callback.dispatchTouchEvent(event)
                override fun dispatchKeyEvent(event:android.view.KeyEvent):Boolean =
                    interceptOfflineWork() || callback.dispatchKeyEvent(event)
                override fun onWindowFocusChanged(hasFocus:Boolean){
                    callback.onWindowFocusChanged(hasFocus)
                    if(hasFocus)listOf(AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEUTRAL).forEach{which->
                        dialog.getButton(which)?.let{action->
                            if(action.text==t(34) || action.text==t(313))action.setTextColor(SiteSuiteStyle.DANGER)
                        }
                    }
                    // An in-flight operation may present a dialog above the gate. Retain the
                    // work dialog and its values, but restore the gate above it.
                    if(hasFocus && !firstWelcome && !locked() && workRestricted())offlineHandler.post{
                        if(!isFinishing && !isDestroyed && window.decorView.hasWindowFocus() && workRestricted()){
                            offlineDialog?.dismiss();offlineDialog=null;showOrHideOfflineGate()
                        }
                    }
                }
            }
            return dialog
        }
    }
    private fun safeOfflineIntent(intent:Intent){
        runCatching{startActivity(intent)}.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
    }
    private fun canStartOfflineTrial():Boolean =
        trialAvailable() && guestTrial==null && !premium.offlinePremium()

    private fun offlinePremiumInfo(copy:SiteOfflineLabels.Copy):AlertDialog {
        val actions=form()
        actions.addView(label(copy.benefit+"\n\n"+premiumTerms(language),16f))
        actions.addView(button(copy.network){
            safeOfflineIntent(Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS))
        })
        if(premium.checkoutEnabled)actions.addView(button(copy.subscription){
            val uri=Uri.parse("https://play.google.com/store/account/subscriptions")
            safeOfflineIntent(Intent(Intent.ACTION_VIEW,uri))
        })
        val dialog=AlertDialog.Builder(this).setTitle(copy.learn)
            .setView(ScrollView(this).apply{addView(actions)})
            .setNegativeButton(t(14),null)
        if(canStartOfflineTrial()){
            val trial=GuestTrialLabels.get(language)
            actions.addView(label(trial.scope,14f))
            dialog.setPositiveButton(trial.start){_,_->startSiteTrial()}
        }
        return dialog.create()
    }
    private fun showOrHideOfflineGate(){
        if(!premiumForeground || isFinishing || isDestroyed || locked() || firstWelcome)return
        if(!workRestricted()){
            offlineDialog?.dismiss();offlineDialog=null
            if(offlineHome){offlineHome=false;render()}
            return
        }
        if(offlineHome || offlineDialog?.isShowing==true)return
        val copy=SiteOfflineLabels.get(language)
        val actions=form()
        addOfflineActions(actions,copy)
        actions.addView(button(copy.back,::returnToOfflineHome).apply{
            tag="site-offline-back";setOnClickListener{ returnToOfflineHome() }
        })
        val dialog=AlertDialog.Builder(this).setTitle(copy.title).setView(ScrollView(this).apply{addView(actions)})
            .setCancelable(false).create()
        dialog.setCanceledOnTouchOutside(false)
        offlineDialog=dialog
        dialog.show()
    }
    private fun addOfflineActions(panel:LinearLayout,copy:SiteOfflineLabels.Copy){
        panel.addView(label(copy.note,16f))
        if(SiteReviewAccess.enabled())panel.addView(reviewEntry())
        panel.addView(button(copy.retry){internet.check();showOrHideOfflineGate()})
        if(canStartOfflineTrial()){
            val trial=GuestTrialLabels.get(language)
            panel.addView(label(trial.scope,14f))
            panel.addView(button(trial.start){startSiteTrial()})
        }
        panel.addView(button(copy.learn){offlinePremiumInfo(copy).show()})
        panel.addView(button(copy.network){
            safeOfflineIntent(Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS))
        })
    }
    private fun returnToOfflineHome(){
        if(!workRestricted())return
        offlineHome=true
        // Explicit Back skips any timed greeting still active from startup.
        welcomeHandler.removeCallbacks(finishGreeting)
        welcomeVisible=false
        offlineDialog?.dismiss();offlineDialog=null
        workDialogs.filter{it.isShowing && it !== savingDialog}.forEach{it.dismiss()}
        workDialogs.clear()
        cancelReportInterstitial()
        guideVisible=false
        personalSettingsOpen=false;pdfLayoutOpen=false;premiumPageOpen=false
        screen=SiteNavigation.HOME
        render()
    }
    override fun dispatchTouchEvent(event:android.view.MotionEvent):Boolean {
        if(!offlineHome && !locked() && !firstWelcome && interceptOfflineWork())return true
        return super.dispatchTouchEvent(event)
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val premiumDelegate=lazy{SitePremium(this,{internet.validated()},::onPremiumChanged)}
    private val premium by premiumDelegate
    private val adsDelegate=lazy{SiteAds(this)}
    private val ads by adsDelegate
    private val reportInterstitial = SiteReportInterstitialPlacement()
    private var premiumPageOpen=false
    private var paidPremiumRow: Button? = null
    private lateinit var dao: SiteDao
    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private var screen = SiteNavigation.HOME
    private var personalSettingsOpen=false
    private var pdfLayoutOpen=false
    private var calendarDay=LocalDate.now()
    private var calendarStart=java.time.YearMonth.from(calendarDay)
    private var calendarNotificationsAllowed:Boolean?=null
    private var calendarExactAlarmsAllowed:Boolean?=null
    private var homeProjectId:String?=null
    private var estimateProjectId:String?=null
    private var welcomeVisible = false
    private var firstWelcome = false
    private var guideVisible = false
    private var guideChapterId: String? = null
    private var guideHandledThisLaunch = false
    private var guideDontShowChecked = false
    private var guideForeground = false
    private var guideDialog: AlertDialog? = null
    private var guideManual: Pair<String, SiteGuide.Manual>? = null
    private var welcomeDeadline = 0L
    private val welcomeHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private val premiumHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private val timerHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private var shiftDeadlineElapsed:Long?=null
    private val shiftDeadlineCheck=object:Runnable{
        override fun run(){
            if(!premiumForeground || isFinishing || isDestroyed)return
            if(busy){timerHandler.postDelayed(this,1000L);return}
            shiftDeadlineElapsed=null
            refresh()
        }
    }
    private fun planShiftDeadline(){
        timerHandler.removeCallbacks(shiftDeadlineCheck)
        if(!premiumForeground)return
        val now=ShiftTimerStore.clock(this)
        val remaining=SiteShiftAutoStop.remaining(this,now)
        val previouslyDue=shiftDeadlineElapsed?.let{it<=now.elapsed}==true
        shiftDeadlineElapsed=remaining?.let{now.elapsed+it}
        runCatching{SiteShiftAutoStop.schedule(this,remaining)}
        if(previouslyDue)timerHandler.post(shiftDeadlineCheck)
        else if(remaining!=null)timerHandler.postDelayed(shiftDeadlineCheck,remaining)
    }
    private var timerText:TextView?=null
    private var timerState:ShiftTimer?=null
    private val timerTick=object:Runnable{
        override fun run(){
            val view=timerText ?: return
            val timer=timerState ?: return
            val elapsed=runCatching{timer.duration(ShiftTimerStore.clock(this@MainActivity))}.getOrNull()
            view.text=if(elapsed==null)"—" else t(50)+": "+WorkTime.formatDuration(elapsed.worked/60000L)+" · "+t(48)+": "+elapsed.breaks/60000L
            if(!timer.stopped)timerHandler.postDelayed(this,1000L)
        }
    }
    private var crewTimerScroll: ScrollView? = null
    private val crewTimerViews=mutableListOf<Pair<TextView,ShiftTimer>>()
    private val crewTimerTick=object:Runnable{
        override fun run(){
            val clock=ShiftTimerStore.clock(this@MainActivity)
            crewTimerViews.forEach{(view,timer)->
                val elapsed=runCatching{timer.duration(clock)}.getOrNull()
                view.text=if(elapsed==null)"—" else t(50)+": "+WorkTime.formatDuration(elapsed.worked/60000L)+" · "+t(48)+": "+elapsed.breaks/60000L
            }
            if(crewTimerViews.any{!it.second.stopped})timerHandler.postDelayed(this,1000L)
        }
    }
    private val guestTrialStore by lazy { GuestTrialStore(this) }
    @Volatile private var guestTrial: GuestTrial.Record? = null
    private var premiumForeground=false
    private val trialTick=Runnable { updateGuestTrial() }
    private val premiumTick=object:Runnable{
        override fun run(){
            if(!premiumForeground || isDestroyed || isFinishing)return
            refreshPremium()
            premiumHandler.postDelayed(this,120000L)
        }
    }
    private val finishGreeting=Runnable {
        if(welcomeVisible && !firstWelcome && !isFinishing && !isDestroyed){
            welcomeVisible=false
            render()
            showOrHideOfflineGate()
        }
    }
    private var clients = emptyList<Client>()
    private var projects = emptyList<Project>()
    private var diary = emptyList<DiaryEntry>()
    private var photos = emptyList<DiaryPhotoInfo>()
    private var pendingDiaryId: String? = null
    private var pendingPdf: String? = null
    private var pendingExportName: String? = null
    private var pendingPrivateBackupAuthorization:String?=null
    private var pendingSharedPdfSave: SitePdfDestination.Pending? = null
    private var workers = emptyList<Worker>()
    private var diaryWorkerIds=emptyMap<String,List<String>>()
    private var projectWorkerIds=emptyMap<String,List<String>>()
    private var defectWorkerIds=emptyMap<String,List<String>>()
    private var taskWorkerIds=emptyMap<String,List<String>>()
    private var shifts = emptyList<WorkShift>()
    private var shiftTaskTimes=emptyList<ShiftTaskTime>()
    private var timeProjectId: String? = null
    private var timeWorkerId: String? = null
    private var timeFrom: LocalDate? = null
    private var timeTo: LocalDate? = null
    private var tasks = emptyList<SiteTask>()
    private var projectAreas=emptyList<ProjectArea>()
    private var taskAreaIds=emptyMap<String,String>()
    private var shiftAreaIds=emptyMap<String,String>()
    private var taskAreaFilter:String?=null
    private var timeAreaFilter:String?=null
    private var checklistTemplates=emptyList<ChecklistTemplate>()
    private var checklistRuns=emptyList<ChecklistRun>()
    private var checklistProjectId:String?=null
    private var stockMoves=emptyList<StockMove>()
    private var stockProjectId:String?=null
    private var taskDependencies = emptyList<TaskDependency>()
    private var taskProjectId: String? = null
    private var taskStatus: String? = null
    private var estimates = emptyList<Estimate>()
    private var estimateLines = emptyList<EstimateLine>()
    private var selectedEstimateId: String? = null
    private var changes = emptyList<ChangeOrder>()
    private var changeEstimateId: String? = null
    private var financialEntries = emptyList<FinancialEntry>()
    private var receipts = emptyList<ReceiptInfo>()
    private var financeProjectId: String? = null
    private var financeCurrency = "EUR"
    private var financeEstimateId: String? = null
    private var pendingReceiptId: String? = null
    private var pendingScanProjectId: String? = null
    private var pendingScanCurrency: String? = null
    private var safetyRounds = emptyList<SafetyRound>()
    private var safetyCounts = emptyList<SafetyCount>()
    private var safetyFindings = emptyList<SafetyFinding>()
    private var selectedSafetyId: String? = null
    private var safetyPhotos = emptyList<SafetyPhotoInfo>()
    private var safetyProjectId: String? = null
    private var pendingSafetyFinding: String? = null
    private var pendingSafetyPhase: String? = null
    private var suppliers=emptyList<Supplier>()
    private var purchases=emptyList<PurchaseItem>()
    private var purchaseDeliveries=emptyList<PurchaseDelivery>()
    private var purchaseProjectId:String?=null
    private var selectedPurchaseId:String?=null
    private var handovers=emptyList<Handover>()
    private var handoverDefects=emptyList<HandoverDefect>()
    private var siteDefects=emptyList<SiteDefect>()
    private var siteDefectPhotos=emptyList<SiteDefectPhotoInfo>()
    private var defectsProjectId:String?=null
    private var pendingSiteDefect:String?=null
    private var selectedHandoverId:String?=null
    private var handoverProjectId:String?=null
    private var warranties=emptyList<Warranty>()
    private var warrantyEvents=emptyList<WarrantyEvent>()
    private var warrantyPhotos=emptyList<WarrantyPhotoInfo>()
    private var selectedWarrantyId:String?=null
    private var warrantyProjectId:String?=null
    private var pendingWarrantyEvent:String?=null
    private var pendingWarrantyPhase:String?=null
    private var bundleProjectId:String?=null
    private var bundleInternal=false
    private var bundleSelection=linkedSetOf<String>()
    private var pendingCameraName:String?=null
    private var pendingCameraTarget:Int=0
    private var photoImportInFlight=false
    private var handoverPhotos=emptyList<HandoverPhotoInfo>()
    private var pendingHandoverDefect:String?=null
    private var pendingHandoverPhase:String?=null
    private var markupDraftName:String?=null
    private var markupKind:String?=null
    private var markupId:String?=null
    private var markupView:PhotoMarkupView?=null
    private var restoreMarkup=false
    private var ready = false
    private var busy = false
    private var savingDialog: AlertDialog? = null
    private var diaryProjectId: String? = null
    private val prefs by lazy { getSharedPreferences("site_settings", MODE_PRIVATE) }
    private var language = "en"
    private fun t(key: Int) = Labels.text(language, key)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
    private fun background(color: Int, radius: Int = 12) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun label(value: String, size: Float = 16f) = TextView(this).apply {
        text=value;SiteSuiteStyle.text(this,size);setPadding(dp(4),dp(6),dp(4),dp(6))
    }
    private fun button(value: String, action: () -> Unit) =
        actionButton(value, if(value==t(34) || value==t(313)) SiteSuiteStyle.Action.DANGER else SiteSuiteStyle.Action.SECONDARY, action)
    private fun actionButton(value:String,role:SiteSuiteStyle.Action,action:()->Unit) = Button(this).apply {
        text=value;SiteSuiteStyle.button(this,role,compact=value=="‹" || value=="›")
        setOnClickListener{if(!busy)action()}
    }
    private fun outlineButton(value:String,icon:Int,action:()->Unit)=button(value,action).apply{
        setCompoundDrawablesRelativeWithIntrinsicBounds(icon,0,0,0)
        compoundDrawablePadding=dp(12)
        compoundDrawableTintList=android.content.res.ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),
            intArrayOf(SiteSuiteStyle.DISABLED_INK,SiteSuiteStyle.ACCENT))
    }
    private fun checkBox()=CheckBox(this).apply{
        SiteSuiteStyle.text(this,16f);minimumHeight=dp(SiteSuiteStyle.TOUCH)
        setPaddingRelative(dp(4),dp(6),dp(8),dp(6))
    }
    private fun setPanel(view:View)=SiteSuiteStyle.panel(view)
    private fun homeColumns()=SiteSuiteStyle.columns(resources.configuration.screenWidthDp,resources.configuration.fontScale)
    private fun pencil(view:TextView){
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,R.drawable.ic_edit_pencil,0)
        view.compoundDrawablePadding=dp(10)
        view.compoundDrawableTintList=android.content.res.ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),
            intArrayOf(Color.TRANSPARENT,Color.rgb(35,101,93)))
    }
    private fun styleInput(input:EditText){
        input.textSize=16f
        input.minimumHeight=dp(48)
        SiteSuiteStyle.field(input)
        input.setPaddingRelative(dp(12),dp(10),dp(12),dp(10))
        pencil(input)
    }
    private fun fieldLabel(value:String)=label(value,16f).apply{setTypeface(null,Typeface.BOLD);setTextColor(SiteSuiteStyle.INK)}
    private fun addEntryButton(value:String,action:()->Unit)=actionButton(value,SiteSuiteStyle.Action.PRIMARY,action).apply{
        setTypeface(null,Typeface.BOLD)
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_add_entry,0,0,0)
        compoundDrawableTintList=textColors
        compoundDrawablePadding=dp(8)
    }
    private fun pdfAction(value:String=t(36),enabled:Boolean=true,action:()->Unit)=button(value,action).apply{
        isEnabled=enabled
    }
    private fun editEntryButton(value:String,action:()->Unit)=button(value,action).apply{
        setTypeface(null,Typeface.BOLD);pencil(this)
    }
    private fun editableDirectory(title:Int,add:Int,rows:List<String>,create:()->Unit,edit:(Int)->Unit){
        val adapter=object:ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,rows){
            override fun getView(position:Int,convertView:View?,parent:android.view.ViewGroup):View{
                return (super.getView(position,convertView,parent) as TextView).apply{
                    setTypeface(null,Typeface.BOLD);textSize=16f;minimumHeight=dp(52)
                    setPaddingRelative(dp(16),dp(10),dp(16),dp(10));pencil(this)
                }
            }
        }
        val dlg=workDialog().setTitle(t(title))
            .setAdapter(adapter){_,i->edit(i)}
            .setNegativeButton(t(14),null)
            .setPositiveButton(t(add)){_,_->create()}.create()
        dlg.setOnShowListener{
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).apply{
                setTypeface(null,Typeface.BOLD)
                setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_add_entry,0,0,0)
                compoundDrawableTintList=textColors
                compoundDrawablePadding=dp(5)
            }
        }
        dlg.show()
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        onBackPressedDispatcher.addCallback(this,object:androidx.activity.OnBackPressedCallback(true){
            override fun handleOnBackPressed(){
                if(handleSiteBack())return
                isEnabled=false
                try{onBackPressedDispatcher.onBackPressed()}
                finally{isEnabled=true}
            }
        })
        sharedFolderPickerAuthorization=state?.getString("sharedFolderPickerAuthorization")
        language = prefs.getString("ui_language", "en") ?: "en"
        checklistProjectId=state?.getString("checklistProjectId");stockProjectId=state?.getString("stockProjectId")
        screen = state?.getInt("screen") ?: SiteNavigation.HOME
        if(screen !in SiteNavigation.screens) screen=SiteNavigation.HOME
        personalSettingsOpen=screen==3 && state?.getBoolean("personalSettingsOpen")==true
        pdfLayoutOpen=screen==3 && state?.getBoolean("pdfLayoutOpen")==true
        premiumPageOpen=screen==3 && state?.getBoolean("premiumPageOpen")==true
        calendarDay=runCatching{LocalDate.parse(state?.getString("calendarDay") ?: LocalDate.now().toString())}.getOrDefault(LocalDate.now())
        calendarStart=runCatching{java.time.YearMonth.parse(state?.getString("calendarStart") ?: java.time.YearMonth.from(calendarDay).toString())}.getOrDefault(java.time.YearMonth.from(calendarDay))
        // An old notification intent is not a new navigation request after recreation.
        if(state==null)intent.getStringExtra("calendar_day")?.let{value->
            runCatching{LocalDate.parse(value)}.getOrNull()?.let{calendarDay=it;calendarStart=java.time.YearMonth.from(it);screen=SiteNavigation.HOME;personalSettingsOpen=false}
        }
        homeProjectId=state?.getString("homeProjectId") ?: prefs.getString("home_project",null)
        estimateProjectId=state?.getString("estimateProjectId")
        val completed=SiteProfile.onboarded(prefs.getBoolean("onboarding_complete",false),prefs.contains("skip_welcome"))
        if(completed && !prefs.getBoolean("onboarding_complete",false))prefs.edit().putBoolean("onboarding_complete",true).apply()
        firstWelcome=state?.getBoolean("firstWelcome") ?: !completed
        guideVisible=state?.getBoolean("guideVisible") == true
        guideChapterId=state?.getString("guideChapterId")
        guideHandledThisLaunch=state?.getBoolean("guideHandledThisLaunch") == true
        guideDontShowChecked=state?.getBoolean("guideDontShowChecked") == true
        welcomeVisible=state?.getBoolean("welcomeVisible") ?: true
        welcomeDeadline=state?.getLong("welcomeDeadline") ?: (android.os.SystemClock.elapsedRealtime()+SiteProfile.GREETING_MS)
        if(welcomeVisible && !firstWelcome && welcomeDeadline<=android.os.SystemClock.elapsedRealtime())welcomeVisible=false
        diaryProjectId = state?.getString("diaryProjectId")
        pendingCameraName=state?.getString("pendingCameraName")
        pendingCameraTarget=state?.getInt("pendingCameraTarget") ?: 0
        pendingDiaryId = state?.getString("pendingDiaryId")
        pendingPdf = state?.getString("pendingPdf")
        pendingExportName = state?.getString("pendingExportName")
        pendingPrivateBackupAuthorization=state?.getString("pendingPrivateBackupAuthorization")
        pendingSharedPdfSave = SitePdfDestination.Pending.restore(state)
        taskAreaFilter=state?.getString("taskAreaFilter")
        timeAreaFilter=state?.getString("timeAreaFilter")
        timeProjectId = state?.getString("timeProjectId")
        timeWorkerId = state?.getString("timeWorkerId")
        timeFrom = state?.getString("timeFrom")?.let(LocalDate::parse)
        timeTo = state?.getString("timeTo")?.let(LocalDate::parse)
        taskProjectId = state?.getString("taskProjectId")
        taskStatus = state?.getString("taskStatus")
        selectedEstimateId=state?.getString("selectedEstimateId")
        changeEstimateId=state?.getString("changeEstimateId")
        financeProjectId=state?.getString("financeProjectId")
        financeCurrency=EstimateMath.defaultCurrency(state?.getString("financeCurrency") ?: defaultCurrency())
        financeEstimateId=state?.getString("financeEstimateId")
        pendingReceiptId=state?.getString("pendingReceiptId")
        pendingScanProjectId=state?.getString("pendingScanProjectId")
        pendingScanCurrency=state?.getString("pendingScanCurrency")
        selectedSafetyId=state?.getString("selectedSafetyId")
        safetyProjectId=state?.getString("safetyProjectId")
        pendingSafetyFinding=state?.getString("pendingSafetyFinding")
        pendingSafetyPhase=state?.getString("pendingSafetyPhase")
        purchaseProjectId=state?.getString("purchaseProjectId")
        selectedPurchaseId=state?.getString("selectedPurchaseId")
        selectedHandoverId=state?.getString("selectedHandoverId")
        handoverProjectId=state?.getString("handoverProjectId")
        bundleProjectId=state?.getString("bundleProjectId")
        bundleInternal=state?.getBoolean("bundleInternal") ?: false
        bundleSelection.addAll(state?.getStringArrayList("bundleSelection").orEmpty())
        selectedWarrantyId=state?.getString("selectedWarrantyId")
        warrantyProjectId=state?.getString("warrantyProjectId")
        pendingWarrantyEvent=state?.getString("pendingWarrantyEvent")
        pendingWarrantyPhase=state?.getString("pendingWarrantyPhase")
        pendingHandoverDefect=state?.getString("pendingHandoverDefect")
        pendingSiteDefect=state?.getString("pendingSiteDefect")
        defectsProjectId=state?.getString("defectsProjectId")
        pendingHandoverPhase=state?.getString("pendingHandoverPhase")
        markupDraftName=state?.getString("markupDraftName")
        markupKind=state?.getString("markupKind")
        markupId=state?.getString("markupId")
        restoreMarkup=markupDraftName!=null && markupKind!=null && markupId!=null
        dao = SiteDatabase.get(this).dao()
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(SiteSuiteStyle.ENTRY_CANVAS) }
        root.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(insets.systemWindowInsetLeft + dp(12), insets.systemWindowInsetTop + dp(8), insets.systemWindowInsetRight + dp(12), insets.systemWindowInsetBottom + dp(8))
            insets
        }
        setContentView(root)
        if (trialAvailable()) guestTrial = guestTrialStore.current()
        root.requestApplyInsets()
        if(locked()) render() else startUnlockedSite()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("sharedFolderPickerAuthorization",sharedFolderPickerAuthorization)
        pendingSharedPdfSave?.store(outState)
        outState.putString("pendingPrivateBackupAuthorization",pendingPrivateBackupAuthorization)
        outState.putString("pendingSiteDefect",pendingSiteDefect)
        outState.putString("defectsProjectId",defectsProjectId)
        outState.putBoolean("guideVisible", guideVisible)
        outState.putString("guideChapterId", guideChapterId)
        outState.putBoolean("guideHandledThisLaunch", guideHandledThisLaunch)
        outState.putBoolean("guideDontShowChecked", guideDontShowChecked)
        outState.putString("pendingExportName", pendingExportName)
        outState.putString("taskAreaFilter",taskAreaFilter);outState.putString("timeAreaFilter",timeAreaFilter)
        outState.putString("checklistProjectId",checklistProjectId);outState.putString("stockProjectId",stockProjectId);outState.putInt("screen", screen); outState.putBoolean("personalSettingsOpen",personalSettingsOpen);outState.putBoolean("pdfLayoutOpen",pdfLayoutOpen);outState.putBoolean("premiumPageOpen",premiumPageOpen); outState.putString("calendarDay",calendarDay.toString());outState.putString("calendarStart",calendarStart.toString()); outState.putString("diaryProjectId", diaryProjectId); outState.putString("pendingDiaryId",pendingDiaryId); outState.putString("pendingPdf",pendingPdf); outState.putString("timeProjectId",timeProjectId); outState.putString("timeWorkerId",timeWorkerId); outState.putString("timeFrom",timeFrom?.toString()); outState.putString("timeTo",timeTo?.toString()); outState.putString("taskProjectId",taskProjectId); outState.putString("taskStatus",taskStatus); outState.putString("selectedEstimateId",selectedEstimateId); outState.putString("changeEstimateId",changeEstimateId); outState.putString("financeProjectId",financeProjectId); outState.putString("financeCurrency",financeCurrency); outState.putString("financeEstimateId",financeEstimateId); outState.putString("pendingReceiptId",pendingReceiptId); outState.putString("pendingScanProjectId",pendingScanProjectId); outState.putString("pendingScanCurrency",pendingScanCurrency); outState.putBoolean("welcomeVisible",welcomeVisible); outState.putBoolean("firstWelcome",firstWelcome); outState.putLong("welcomeDeadline",welcomeDeadline); outState.putString("selectedSafetyId",selectedSafetyId); outState.putString("safetyProjectId",safetyProjectId); outState.putString("pendingSafetyFinding",pendingSafetyFinding); outState.putString("pendingSafetyPhase",pendingSafetyPhase); outState.putString("purchaseProjectId",purchaseProjectId); outState.putString("selectedPurchaseId",selectedPurchaseId); outState.putString("selectedHandoverId",selectedHandoverId); outState.putString("handoverProjectId",handoverProjectId); outState.putString("selectedWarrantyId",selectedWarrantyId); outState.putString("warrantyProjectId",warrantyProjectId); outState.putString("pendingWarrantyEvent",pendingWarrantyEvent); outState.putString("pendingWarrantyPhase",pendingWarrantyPhase); outState.putString("bundleProjectId",bundleProjectId);outState.putBoolean("bundleInternal",bundleInternal);outState.putStringArrayList("bundleSelection",ArrayList(bundleSelection)); outState.putString("homeProjectId",homeProjectId);outState.putString("estimateProjectId",estimateProjectId); outState.putString("pendingCameraName",pendingCameraName);outState.putInt("pendingCameraTarget",pendingCameraTarget);outState.putString("pendingHandoverDefect",pendingHandoverDefect);outState.putString("pendingHandoverPhase",pendingHandoverPhase);markupView?.let{view->
            val name=markupDraftName ?: PhotoDraft.newName().also{markupDraftName=it}
            if(runCatching{PhotoDraft.write(cacheDir,name,view.values())}.isFailure)Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
        }
        outState.putString("markupDraftName",markupDraftName);outState.putString("markupKind",markupKind);outState.putString("markupId",markupId);super.onSaveInstanceState(outState) }
    override fun onPostResume(){
        super.onPostResume()
        if(locked() && !automaticUnlockOffered){
            automaticUnlockOffered=true
            if(SiteBiometric.available(this))tryBiometricUnlock()
        }
    }
    override fun onResume(){
        super.onResume()
        if(!locked())resumeSite()
    }
    private fun resumeSite(){
        premiumForeground=true
        planShiftDeadline()
        if(premium.enabled){
            internet.start()
            offlineHandler.removeCallbacks(offlineTick)
            offlineTick.run()
        }
        guideForeground = true
        offerSiteGuideIfReady()
        timerHandler.removeCallbacks(timerTick);if(timerText!=null)timerTick.run()
        timerHandler.removeCallbacks(crewTimerTick);if(crewTimerViews.isNotEmpty())crewTimerTick.run()
        premiumHandler.removeCallbacks(premiumTick)
        if(premium.enabled && premium.checkoutEnabled)premiumTick.run()
        updateGuestTrial()
        runCatching{
            SiteCalendar.channel(this)
            val allowed=SiteCalendar.notificationsAllowed(this)
            val exact=SiteCalendar.exactAlarmsAllowed(this)
            if(calendarNotificationsAllowed!=allowed || calendarExactAlarmsAllowed!=exact){
                calendarNotificationsAllowed=allowed
                calendarExactAlarmsAllowed=exact
                SiteCalendar.reschedule(this)
                if(::root.isInitialized && screen==SiteNavigation.HOME && !welcomeVisible)render()
            }
        }
    }
    override fun onPause(){
        cancelReportInterstitial()
        guideForeground = false
        timerHandler.removeCallbacks(shiftDeadlineCheck)
        timerHandler.removeCallbacks(timerTick)
        timerHandler.removeCallbacks(crewTimerTick)
        offlineHandler.removeCallbacks(offlineTick)
        premiumForeground=false;premiumHandler.removeCallbacks(premiumTick);premiumHandler.removeCallbacks(trialTick)
        super.onPause()
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent);setIntent(intent)
        val day=intent.getStringExtra("calendar_day")?.let{runCatching{LocalDate.parse(it)}.getOrNull()} ?: return
        calendarDay=day;calendarStart=java.time.YearMonth.from(day)
        if(!busy && !firstWelcome){welcomeVisible=false;welcomeHandler.removeCallbacks(finishGreeting);navigate(SiteNavigation.HOME)}
    }
    private fun calendarNotificationSettings(request:Boolean){
        SiteCalendar.channel(this)
        if(request && android.os.Build.VERSION.SDK_INT>=33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),1920)
        }else{
            try{startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,packageName))}
            catch(e:Exception){Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
        }
    }
    private fun addCalendarReminderSettings(parent:LinearLayout){
        if(!SiteCalendar.notificationsAllowed(this)){
            parent.addView(label(t(350),14f))
            parent.addView(button(t(351)){calendarNotificationSettings(false)})
        }else if(!SiteCalendar.exactAlarmsAllowed(this) && android.os.Build.VERSION.SDK_INT>=31){
            val wording=CalendarReminderLabels.forLanguage(language)
            parent.addView(label(wording.delay,14f))
            parent.addView(button(wording.enable){
                val settings=Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    android.net.Uri.fromParts("package",packageName,null))
                runCatching{startActivity(settings)}.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            })
        }
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==1920){
            calendarNotificationsAllowed=SiteCalendar.notificationsAllowed(this)
            if(calendarNotificationsAllowed==true)runCatching{SiteCalendar.reschedule(this)}
            if(!isFinishing && !isDestroyed && screen==SiteNavigation.HOME)render()
        }
    }
    override fun onDestroy() {
        drivePreviewCancelled?.set(true)
        offlineHandler.removeCallbacksAndMessages(null)
        offlineDialog?.dismiss();offlineDialog=null
        if(internetDelegate.isInitialized())internet.close()
        guideDialog?.dismiss(); guideDialog = null
        timerHandler.removeCallbacks(timerTick);timerText=null;timerHandler.removeCallbacks(crewTimerTick);crewTimerViews.clear();premiumForeground=false;premiumHandler.removeCallbacks(premiumTick);premiumHandler.removeCallbacks(trialTick);welcomeHandler.removeCallbacks(finishGreeting);if(adsDelegate.isInitialized())ads.close();if(premiumDelegate.isInitialized())premium.close();worker.shutdown(); super.onDestroy() }
    private fun refresh(write: (() -> Unit)? = null) {
        if (busy) return
        busy = true
        worker.execute {
            val written=runCatching { write?.invoke() }
            val result=written.mapCatching {
                SiteShiftAutoStop.reconcile(this)
                SiteSnapshot.read(dao)
            }
            if(result.isSuccess)runCatching{SiteCalendar.reconcile(this)}.onFailure{android.util.Log.w("SiteCalendar","Linked reminder refresh failed")}
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                busy = photoImportInFlight
                result.onSuccess { snapshot ->
                    clients=snapshot.clients
                    projects=snapshot.projects
                    diary=snapshot.diary
                    photos=snapshot.photos
                    workers=snapshot.workers
                    diaryWorkerIds=snapshot.diaryWorkers.groupBy({it.diaryId},{it.workerId})
                    projectWorkerIds=snapshot.projectWorkers.groupBy({it.projectId},{it.workerId})
                    defectWorkerIds=snapshot.defectWorkers.groupBy({it.defectId},{it.workerId})
                    taskWorkerIds=snapshot.taskWorkers.groupBy({it.taskId},{it.workerId})
                    shifts=snapshot.shifts
                    shiftTaskTimes=snapshot.shiftTaskTimes
                    tasks=snapshot.tasks
                    projectAreas=snapshot.projectAreas
                    taskAreaIds=snapshot.taskAreas.associate{it.taskId to it.areaId}
                    shiftAreaIds=snapshot.shiftAreas.associate{it.shiftId to it.areaId}
                    taskAreaFilter=taskAreaFilter?.takeIf{id->projectAreas.any{it.id==id}}
                    timeAreaFilter=timeAreaFilter?.takeIf{id->projectAreas.any{it.id==id}}
                    checklistTemplates=snapshot.checklistTemplates;checklistRuns=snapshot.checklistRuns;stockMoves=snapshot.stockMoves
                    taskDependencies=snapshot.taskDependencies
                    estimates=snapshot.estimates
                    estimateLines=snapshot.estimateLines
                    changes=snapshot.changes
                    financialEntries=snapshot.financialEntries
                    receipts=snapshot.receipts
                    safetyRounds=snapshot.safetyRounds
                    safetyCounts=snapshot.safetyCounts
                    safetyFindings=snapshot.safetyFindings
                    safetyPhotos=snapshot.safetyPhotos
                    suppliers=snapshot.suppliers
                    purchases=snapshot.purchases
                    purchaseDeliveries=snapshot.purchaseDeliveries
                    handovers=snapshot.handovers
                    handoverDefects=snapshot.handoverDefects
                    siteDefects=snapshot.siteDefects
                    siteDefectPhotos=snapshot.siteDefectPhotos
                    warranties=snapshot.warranties
                    warrantyEvents=snapshot.warrantyEvents
                    warrantyPhotos=snapshot.warrantyPhotos
                    handoverPhotos=snapshot.handoverPhotos
                    ready=true
                    savingDialog?.dismiss()
                }.onFailure {
                    // A committed write must never be resubmitted just because reloading failed.
                    if(write!=null && written.isSuccess) { savingDialog?.dismiss(); ready=false }
                    else savingDialog?.let { dialog ->
                        dialog.setCancelable(true)
                        dialog.setCanceledOnTouchOutside(true)
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = true
                    }
                    val message=if(it is DeleteBlocked)
                        RecordDeleteLabels.get(language).blocked else t(18)
                    Toast.makeText(this,message,Toast.LENGTH_LONG).show()
                }
                savingDialog = null
                render()
                if(restoreMarkup && ready && !busy){
                    restoreMarkup=false
                    val kind=markupKind;val id=markupId
                    if(kind!=null && id!=null)editPhoto(kind,id,markupDraftName)
                }
            }
        }
    }
    private fun navigate(id:Int,projectScope:Boolean=false,explicitExportHome:Boolean=false) {
        if(busy || id !in SiteNavigation.screens || workRestricted())return
        val showReportAd = explicitExportHome && id == SiteNavigation.HOME && screen != id &&
            reportInterstitial.consumeExplicitHome(screen, mayShowReportInterstitial(), android.os.SystemClock.elapsedRealtime())
        if(screen != id && !showReportAd) cancelReportInterstitial()
        personalSettingsOpen=false;pdfLayoutOpen=false;premiumPageOpen=false
        val project=if(projectScope)projects.find{it.id==homeProjectId}?.id else null
        when(id){
            2->diaryProjectId=project
            4->{timeProjectId=project;timeWorkerId=null;timeFrom=null;timeTo=null;timeAreaFilter=null}
            5->{taskProjectId=project;taskStatus=null;taskAreaFilter=null}
            6->{estimateProjectId=project;selectedEstimateId=null}
            7->{estimateProjectId=project;changeEstimateId=null}
            8->{financeProjectId=project;financeEstimateId=null;financeCurrency=defaultCurrency()}
            9->{safetyProjectId=project;selectedSafetyId=null}
            10->{purchaseProjectId=project;selectedPurchaseId=null}
            11->{handoverProjectId=project;selectedHandoverId=null}
            12->{warrantyProjectId=project;selectedWarrantyId=null}
            13->{bundleProjectId=project;bundleSelection.clear()}
            15->checklistProjectId=project
            16->stockProjectId=project
            SiteNavigation.DEFECTS->defectsProjectId=project
        }
        if(screen!=id)crewTimerScroll=null
        screen=id;render()
        if(showReportAd && adsDelegate.isInitialized()) ads.showReportInterstitial(::mayShowReportInterstitial)
    }
    /** Handle the same screens for a button or the modern system Back gesture. */
    private fun handleSiteBack():Boolean {
        if(locked()){finish();return true}
        if(!firstWelcome && interceptOfflineWork())return true
        if(guideVisible){
            if(guideChapterId!=null){guideChapterId=null;render()}else closeSiteGuide()
            return true
        }
        drivePreviewCancelled?.let{it.set(true);return true}
        if(busy)return true
        if(welcomeVisible){
            if(firstWelcome)return false
            welcomeHandler.removeCallbacks(finishGreeting);welcomeVisible=false;render();return true
        }
        if(screen==4 && timeWorkerId!=null){timeWorkerId=null;render();return true}
        if(screen==3 && (personalSettingsOpen || pdfLayoutOpen || premiumPageOpen)){closeSettingsSubpage();return true}
        if(screen!=SiteNavigation.HOME){navigate(SiteNavigation.HOME);return true}
        return false
    }
    private fun navigationTile(id:Int,key:Int,selected:Boolean=false,projectScope:Boolean=false):LinearLayout {
        val green=SiteSuiteStyle.ACCENT
        val box=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL
            minimumHeight=dp(SiteSuiteStyle.TILE);setPadding(dp(12),dp(10),dp(12),dp(10))
            SiteSuiteStyle.tile(this,selected)
            isClickable=true;isFocusable=true
            contentDescription=t(key)
            setOnClickListener{navigate(id,projectScope)}
        }
        box.addView(SiteModuleIcon(this,id,green),LinearLayout.LayoutParams(dp(24),dp(24)))
        box.addView(label(t(key),16f).apply{setTypeface(null,Typeface.BOLD);setPaddingRelative(dp(12),dp(2),0,dp(2))},LinearLayout.LayoutParams(0,-2,1f))
        return box
    }
    private fun render() {
        planShiftDeadline()
        val crewScrollPosition=crewTimerScroll?.scrollY ?: 0
        crewTimerScroll=null
        timerHandler.removeCallbacks(timerTick);timerText=null;timerState=null
        timerHandler.removeCallbacks(crewTimerTick);crewTimerViews.clear()
        if(adsDelegate.isInitialized())ads.detach()
        paidPremiumRow=null
        root.removeAllViews()
        val appLocked=locked()
        root.setBackgroundColor(if(appLocked || welcomeVisible) SiteSuiteStyle.ENTRY_CANVAS else SiteSuiteStyle.CANVAS)
        if(appLocked){renderAppLock();return}
        if(welcomeVisible) { renderWelcome(); return }
        if (guideVisible) {
            val manual = siteGuideManual()
            if (manual != null) { renderSiteGuide(manual); return }
            guideVisible = false
        }
        if(offlineHome && workRestricted()){
            val panel=form().apply{tag="site-offline-home"}
            val copy=SiteOfflineLabels.get(language)
            panel.addView(label(t(270),22f))
            panel.addView(label(copy.title,20f))
            addOfflineActions(panel,copy)
            for(group in SiteNavigation.homeGroups){
                panel.addView(label(t(group.label),18f))
                group.modules.forEach{module->
                    panel.addView(navigationTile(module.id,module.label).apply{
                        setOnClickListener(null)
                        isEnabled=false;isClickable=false;isFocusable=false;alpha=.55f
                    })
                }
            }
            root.addView(ScrollView(this).apply{addView(panel)})
            return
        }
        val header=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL
            SiteSuiteStyle.brandBar(this)
        }
        val brandSize=dp(SiteSuiteStyle.HEADER_ICON_DP)
        header.addView(headerBrandIcon(),LinearLayout.LayoutParams(brandSize,brandSize))
        header.addView(View(this),LinearLayout.LayoutParams(0,0,1f))
        if(screen!=SiteNavigation.HOME)header.addView(button(t(270)){navigate(SiteNavigation.HOME,explicitExportHome=true)}.apply{
            maxWidth=dp((resources.configuration.screenWidthDp/3).coerceIn(72,160))
            if(screen==SiteNavigation.CREW_TIMERS)tag="site-crew-home"
        })
        header.addView(LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER
            minimumWidth=dp(48);minimumHeight=dp(48);isClickable=true;isFocusable=true
            contentDescription=t(3);SiteSuiteStyle.tile(this,screen==3)
            addView(SiteModuleIcon(this@MainActivity,3,SiteSuiteStyle.ACCENT),LinearLayout.LayoutParams(dp(24),dp(24)))
            setOnClickListener{navigate(3)}
        },LinearLayout.LayoutParams(dp(48),dp(48)))
        root.addView(header)
        val wide=SiteNavigation.showModuleSidebar(resources.configuration.screenWidthDp,screen)
        val frame=LinearLayout(this).apply{orientation=if(wide)LinearLayout.HORIZONTAL else LinearLayout.VERTICAL}
        if(wide) {
            val side=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(0,dp(8),dp(8),dp(8))}
            fun addSide(id:Int,key:Int){side.addView(navigationTile(id,key,screen==id),LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(5)})}
            addSide(SiteNavigation.HOME,270)
            for(group in SiteNavigation.homeGroups){
                side.addView(label(t(group.label),14f).apply{setTypeface(null,Typeface.BOLD)})
                group.modules.forEach{addSide(it.id,it.label)}
            }
            frame.addView(ScrollView(this).apply{addView(side)},LinearLayout.LayoutParams(dp(226),-1))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        if(screen==SiteNavigation.CREW_TIMERS)crewTimerScroll=scroll
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4),dp(8),dp(4),dp(8)) }
        val centered=android.widget.FrameLayout(this)
        val available=resources.configuration.screenWidthDp-24-(if(wide)226 else 0)
        val bodyWidth=if(available>SiteSuiteStyle.MAX_CONTENT)dp(SiteSuiteStyle.MAX_CONTENT) else -1
        centered.addView(body,android.widget.FrameLayout.LayoutParams(bodyWidth,-2,android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL))
        scroll.addView(centered)
        frame.addView(scroll,if(wide)LinearLayout.LayoutParams(0,-1,1f) else LinearLayout.LayoutParams(-1,-1))
        root.addView(frame, LinearLayout.LayoutParams(-1,0,1f))
        if(premium.enabled && screen!=3)ads.attach(root,siteAdsAllowed())
        if (screen != 3 && !ready) {
            val status=LinearLayout(this).apply{gravity=android.view.Gravity.CENTER_VERTICAL}
            if(busy)status.addView(ProgressBar(this).apply{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO},
                LinearLayout.LayoutParams(dp(24),dp(24)).apply{marginEnd=dp(8)})
            status.addView(label(t(19)))
            body.addView(status)
            if(!busy)body.addView(button(t(151)){refresh()})
            return
        }
        when (screen) {
            SiteNavigation.HOME -> { homeScreen(); offerSiteGuideIfReady() }
            0 -> { body.addView(label(t(0),22f)); body.addView(addEntryButton(t(4)) { clientDialog(null) }); if(clients.isEmpty()) body.addView(label(t(15))); clients.forEach { c -> card(c.name, c.contact,editable=true) { clientDialog(c) } } }
            1 -> { body.addView(label(t(1),22f)); body.addView(addEntryButton(t(5)) { projectDialog(null) })
                if(projects.isNotEmpty() && prefs.contains("tep_workspace"))body.addView(button(t(258)){chooseLocalDocumentProject(readOnly=true)})
                if(projects.isEmpty()) body.addView(label(t(15))); projects.forEach { p -> card(p.name, listOf(p.street,p.city,p.country,clients.find { it.id==p.clientId }?.name.orEmpty()).filter{it.isNotBlank()}.joinToString(" · ")) {
                    homeProjectId=p.id;prefs.edit().putString("home_project",p.id).apply();screen=SiteNavigation.HOME;render()
                };body.addView(button(t(273)+" · "+p.name){showProjectCharts(p)});body.addView(editEntryButton(t(5)+" · "+p.name){projectDialog(p)})
                body.addView(button(ProjectAreaLabels.get(language).areas+" · "+p.name){projectAreaList(p)})
                body.addView(button(t(43)+" ("+projectWorkerIds[p.id].orEmpty().size+") · "+p.name){projectWorkerDialog(p)}) } }
            2 -> diaryScreen()
            3 -> settings()
            4 -> timeScreen()
            5 -> taskScreen()
            6 -> estimateScreen()
            7 -> changeScreen()
            8 -> financeScreen()
            9 -> safetyScreen()
            10 -> purchaseScreen()
            11 -> handoverScreen()
            12 -> warrantyScreen()
            13 -> bundleScreen()
            15 -> checklistScreen()
            16 -> stockScreen()
            SiteNavigation.DEFECTS -> siteDefectsScreen()
            SiteNavigation.CREW_TIMERS -> {
                body.addView(label(CrewTimerLabels.get(language).title,22f))
                crewTimerPanel(projects.find { it.id==homeProjectId }?.id,startFromHome=true)
                if(crewScrollPosition>0)scroll.post { scroll.scrollTo(0,crewScrollPosition) }
            }
        }
    }
    private fun offerSiteGuideIfReady() {
        if(workRestricted())return
        if (isFinishing || isDestroyed || guideVisible || welcomeVisible || !shouldOfferSiteGuide(
            homeReady = ready && !busy && screen == SiteNavigation.HOME,
            foreground = guideForeground,
            showing = guideDialog != null,
            alreadyHandled = guideHandledThisLaunch,
            suppressed = SiteGuidePreference.isSuppressed(this)
        )) return

        val copy = SiteGuideLabels.reminder(language)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(20), dp(6), dp(20), dp(12))
        }
        // Keep the opt-out visible even when the explanation needs to scroll.
        val explanation = ScrollView(this).apply { addView(label(copy.message)) }
        box.addView(explanation, LinearLayout.LayoutParams(-1, 0, 1f))
        val dontShow = CheckBox(this).apply {
            text = copy.dontShowAgain
            isChecked = guideDontShowChecked
            minimumHeight = dp(48)
            setOnCheckedChangeListener { _, checked -> guideDontShowChecked = checked }
        }
        box.addView(dontShow)
        fun finishReminder(open: Boolean) {
            guideHandledThisLaunch = true
            if (guideDontShowChecked) SiteGuidePreference.suppress(this)
            guideDontShowChecked = false
            if (open) openSiteGuide()
        }
        guideDialog = workDialog()
            .setTitle(copy.title)
            .setView(box)
            .setNegativeButton(copy.open) { _, _ -> finishReminder(true) }
            .setPositiveButton(copy.proceed) { _, _ -> finishReminder(false) }
            .setCancelable(false)
            .create().also { dialog ->
                dialog.setOnDismissListener { if (guideDialog === it) guideDialog = null }
                dialog.show()
            }
    }

    private fun siteGuideManual(): SiteGuide.Manual? {
        guideManual?.takeIf { it.first == language }?.let { return it.second }
        return SiteGuide.load(this, language)?.also { guideManual = language to it }
    }

    private fun openSiteGuide() {
        if (siteGuideManual() == null) {
            Toast.makeText(this, t(18), Toast.LENGTH_LONG).show()
            return
        }
        guideVisible = true
        guideChapterId = null
        render()
    }

    private fun closeSiteGuide() {
        guideVisible = false
        guideChapterId = null
        render()
    }

    private fun renderSiteGuide(manual: SiteGuide.Manual) {
        val back = if (screen == 3) t(3) else t(270)
        root.addView(button("‹ $back", ::closeSiteGuide))
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(4), dp(8), dp(4), dp(20))
        }
        fun heading(title: String) = label(title, 24f).apply {
            setTypeface(null, Typeface.BOLD)
            if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        }
        val chapter = manual.chapters.find { it.id == guideChapterId }
        if (chapter == null) {
            content.addView(heading(manual.title))
            content.addView(label(manual.intro))
            content.addView(heading(manual.contents))
            manual.chapters.forEachIndexed { index, item ->
                content.addView(button("${index + 1}. ${item.heading}") {
                    guideChapterId = item.id
                    render()
                })
            }
        } else {
            content.addView(button("‹ ${manual.contents}") { guideChapterId = null; render() })
            content.addView(heading(chapter.heading))
            chapter.paragraphs.forEach { content.addView(label(it)) }
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun homeScreen() {
        body.addView(label(t(270),24f).apply{setTypeface(null,Typeface.BOLD)})
        calendarPanel()
        body.addView(label(t(56),19f).apply{tag="site-home-today-heading";setTypeface(null,Typeface.BOLD)})
        val project=projects.find{it.id==homeProjectId}
        body.addView(button(t(272)+": "+(project?.name ?: t(31))){
            workDialog().setTitle(t(272)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()){_,i->
                homeProjectId=projects.getOrNull(i-1)?.id
                val edit=prefs.edit();if(homeProjectId==null)edit.remove("home_project")else edit.putString("home_project",homeProjectId)
                edit.apply();render()
            }.show()
        })
        if(project!=null)body.addView(label(listOf(project.street,project.city,clients.find{it.id==project.clientId}?.name.orEmpty()).filter{it.isNotBlank()}.joinToString(" · ")))
        val id=project?.id;val today=LocalDate.now()
        val snapshot=SiteSnapshot(clients,projects,diary,photos,workers,shifts,tasks,taskDependencies,estimates,estimateLines,changes,financialEntries,receipts,safetyRounds,safetyCounts,safetyFindings,safetyPhotos,suppliers,purchases,purchaseDeliveries,handovers,handoverDefects,warranties,warrantyEvents,warrantyPhotos,handoverPhotos,checklistTemplates,checklistRuns,stockMoves)
        val summary=DashboardSummary.calculate(snapshot,id,today)
        // Read live timers without changing saved shifts or duration totals.
        val timers=buildList {
            addAll(runCatching{CrewTimerStore.read(this@MainActivity).members.map{it.timer}}.getOrDefault(emptyList()))
            runCatching{ShiftTimerStore.read(this@MainActivity)}.getOrNull()?.let { add(it) }
        }
        val details=DashboardDetails.calculate(snapshot.copy(projectAreas=projectAreas,taskAreas=taskAreaIds.map{SiteTaskArea(it.key,it.value)}),id,today,timers)
        fun metricText(caption:String,value:String,target:Int,warning:Boolean=false,
                       hint:String?=null,action:(()->Unit)?=null):LinearLayout {
            val view=LinearLayout(this).apply{
                orientation=LinearLayout.VERTICAL;setPadding(dp(12),dp(8),dp(12),dp(8));SiteSuiteStyle.tile(this)
                isClickable=true;isFocusable=true
                setOnClickListener{if(!busy){if(action!=null)action() else navigate(target,true)}}
                if(hint!=null)contentDescription=listOf(caption,value,hint).joinToString(" · ")
            }
            view.addView(label(value,26f).apply{setTypeface(null,Typeface.BOLD);setTextColor(if(warning)Color.rgb(159,72,26) else Color.rgb(35,101,93))})
            view.addView(label(caption,14f))
            if(hint!=null)view.addView(label(hint,14f).apply{setTextColor(SiteSuiteStyle.ACCENT)})
            return view
        }
        fun metric(key:Int,value:Int,target:Int)=metricText(t(key),value.toString(),target,value>0 && key!=1)
        val metrics=listOf(Triple(1,summary.projects,1),Triple(279,summary.overdueTasks,5),Triple(280,summary.openSafety,9),
            Triple(281,summary.overduePurchases,10),Triple(282,summary.openHandover,11),Triple(283,summary.openWarranty,12))
        val columns=homeColumns()
        fun rowOf(views:List<View>){
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
            for(view in views)row.addView(view,LinearLayout.LayoutParams(0,-1,1f).apply{setMargins(dp(3),dp(3),dp(3),dp(3))})
            repeat(columns-views.size){row.addView(View(this),LinearLayout.LayoutParams(0,1,1f))}
            body.addView(row,LinearLayout.LayoutParams(-1,-2))
        }
        // Today's workers include both saved shifts and ongoing timers.
        val todayWorkers=metricText(t(25),details.workersToday.toString(),4,hint=t(329)){
            if(!interceptOfflineWork())shiftDialog(null,newProjectId=id,newDate=today,initialWorkerIds=emptySet())
        }.apply{tag="site-home-add-workers"}
        val daily=listOf(
            todayWorkers,
            metricText(t(50),WorkTime.formatDuration(details.minutesToday),4).apply{tag="site-home-work-time"},
            metricText(t(2),details.diaryToday.toString(),2),
            metricText(t(27),details.deliveriesToday.toString(),10)
        )
        daily.chunked(columns).forEach(::rowOf)
        homeCrewTimer(project?.id)
        if (trialEnded() && guestTrial?.dismissed == false) addTrialEndedActions()
        body.addView(button(t(273)+" ›"){chooseProjectCharts(project)})
        metrics.chunked(columns).forEach{group->rowOf(group.map{metric(it.first,it.second,it.third)})}
        if(details.openChecklists>0)body.addView(metricText(t(375)+" · "+t(380),details.openChecklists.toString(),15,true))
        if(details.urgentSafety>0){
            body.addView(metricText(t(153)+" · "+t(280),details.urgentSafety.toString(),9,true))
        }
        body.addView(metricText(t(57)+" · "+t(50),WorkTime.formatDuration(details.minutesWeek),4))
        if(details.taskTotal>0){
            val tasksPanel=LinearLayout(this).apply{
                orientation=LinearLayout.VERTICAL;background=background(Color.WHITE);setPadding(dp(10),dp(8),dp(10),dp(8))
            }
            tasksPanel.addView(label(t(63)+" · "+t(69)+": "+details.tasksDone+"/"+details.taskTotal,18f))
            val bar=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{
                max=details.taskTotal;progress=details.tasksDone;contentDescription=t(69)+": "+details.tasksDone+"/"+details.taskTotal
            }
            tasksPanel.addView(bar,LinearLayout.LayoutParams(-1,dp(14)))
            tasksPanel.addView(label(t(67)+": "+details.tasksActive+" · "+t(68)+": "+details.tasksBlocked,14f))
            tasksPanel.addView(button(t(63)){navigate(5,true)})
            body.addView(tasksPanel)
        }
        if(details.upcoming.isNotEmpty()){
            body.addView(label(DashboardLabels.upcoming(language),19f).apply{setTypeface(null,Typeface.BOLD)})
            for(deadline in details.upcoming.take(5))
                body.addView(button(deadline.date.toString()+" · "+calendarLinkedTitle(deadline)){calendarLinkedDialog(deadline)})
            if(details.upcoming.size>5)body.addView(button(t(345)+" ("+details.upcoming.size+")"){
                val date=details.upcoming.first().date
                calendarDay=date;calendarStart=java.time.YearMonth.from(date);render()
            })
        }
        for(group in SiteNavigation.homeGroups) addModuleGroup(group)
    }
    /** Project-specific analytics remain off the Home screen and read existing records only. */
    private fun chooseProjectCharts(project:Project?){
        if(project!=null){showProjectCharts(project);return}
        if(projects.isEmpty()){Toast.makeText(this,t(16),Toast.LENGTH_LONG).show();return}
        workDialog().setTitle(t(273)).setItems(projects.map{it.name+" · "+it.street}.toTypedArray()){_,i->showProjectCharts(projects[i])}.setNegativeButton(t(14),null).show()
    }

    private fun showProjectCharts(project:Project){
        val f=form().apply{setBackgroundColor(Color.rgb(245,248,246))}
        val green=Color.rgb(35,101,93)
        val blue=Color.rgb(46,111,163)
        val amber=Color.rgb(161,105,24)
        val red=Color.rgb(170,62,54)
        val gray=Color.rgb(105,119,124)
        val palette=listOf(green,blue,amber,Color.rgb(119,87,153),gray)
        val today=LocalDate.now()
        val chart=ProjectChartData.calculate(project.id,today,tasks,shifts,financialEntries)
        val locale=java.util.Locale.forLanguageTag(language)
        val number=java.text.NumberFormat.getNumberInstance(locale).apply{maximumFractionDigits=1}
        fun percent(value:Double)=number.format(value)+"%"
        val formatter=java.time.format.DateTimeFormatter.ofPattern("dd.MM",locale)
        var page:AlertDialog?=null
        fun openModule(target:Int,currency:String?=null){
            page?.dismiss()
            homeProjectId=project.id
            prefs.edit().putString("home_project",project.id).apply()
            if(target==8 && currency!=null){
                financeProjectId=project.id;financeEstimateId=null;financeCurrency=currency
                screen=8;render()
            }else navigate(target,true)
        }
        fun section(parent:LinearLayout,title:String):LinearLayout {
            val panel=LinearLayout(this).apply{
                orientation=LinearLayout.VERTICAL;background=background(Color.WHITE)
                setPadding(dp(12),dp(10),dp(12),dp(10))
            }
            panel.addView(label(title,19f).apply{setTypeface(null,Typeface.BOLD)})
            parent.addView(panel,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)})
            return panel
        }
        fun strong(panel:LinearLayout,value:String,color:Int=green){
            panel.addView(label(value,25f).apply{setTypeface(null,Typeface.BOLD);setTextColor(color)})
        }
        fun progress(panel:LinearLayout,caption:String,ratio:Double,color:Int){
            panel.addView(label(caption,15f))
            val bar=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{
                max=1000;progress=(ratio.coerceIn(0.0,1.0)*1000).toInt()
                progressTintList=android.content.res.ColorStateList.valueOf(color)
                progressBackgroundTintList=android.content.res.ColorStateList.valueOf(Color.rgb(225,234,230))
                contentDescription=caption
            }
            panel.addView(bar,LinearLayout.LayoutParams(-1,dp(12)).apply{bottomMargin=dp(8)})
        }
        fun legend(panel:LinearLayout,caption:String,color:Int){
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL}
            row.addView(View(this).apply{background=background(color,3)},LinearLayout.LayoutParams(dp(12),dp(12)))
            row.addView(label(caption,14f),LinearLayout.LayoutParams(0,-2,1f))
            panel.addView(row)
        }
        fun bars(panel:LinearLayout,values:List<ProjectChartView.Point>,color:Int){
            panel.addView(ProjectChartView(this,values,color,false),LinearLayout.LayoutParams(-1,dp(152)))
            panel.addView(label(values.joinToString(" · "){it.label+": "+it.display},13f))
        }
        f.addView(label(project.name,23f).apply{setTypeface(null,Typeface.BOLD)})
        val address=listOf(project.street,project.city,clients.find{it.id==project.clientId}?.name.orEmpty()).filter{it.isNotBlank()}.joinToString(" · ")
        if(address.isNotEmpty())f.addView(label(address,14f))
        val finance=section(f,t(128))
        val availableEstimates=estimates.filter{it.projectId==project.id}
        val currencies=(chart.finances.keys+availableEstimates.map{it.currency}).distinct().sorted()
        if(currencies.isEmpty()){
            finance.addView(label(t(15)))
        }else{
            val localeCopy=ProjectChartData.netLabel(language)
            val currencyChoice=Spinner(this)
            currencyChoice.contentDescription=t(106)
            fun chartAdapter(values:List<String>)=android.widget.ArrayAdapter(this,android.R.layout.simple_spinner_item,values).apply{setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)}
            currencyChoice.adapter=chartAdapter(currencies)
            finance.addView(currencyChoice,LinearLayout.LayoutParams(-1,-2))
            val financeDetails=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
            finance.addView(financeDetails)
            fun renderFinance(currency:String){
                financeDetails.removeAllViews()
                val data=chart.finances[currency] ?: ProjectChartData.Finance.empty()
                fun money(value:java.math.BigDecimal)=EstimateMath.money(value,currency)
                financeDetails.addView(label(t(130)+" · "+localeCopy))
                strong(financeDetails,money(data.expenses))
                financeDetails.addView(label(t(129)+": "+money(data.income)+" · "+localeCopy))
                financeDetails.addView(label(t(131)+": "+money(data.income-data.expenses),16f).apply{setTextColor(if(data.income>=data.expenses)green else red)})
                if(data.expenses.signum()>0){
                    val points=data.categories.mapIndexedNotNull{i,v->
                        if(v.signum()==0)null else ProjectChartView.Point(t(89+i),v.toDouble(),money(v)+" · "+percent(v.toDouble()/data.expenses.toDouble()*100),palette[i])
                    }
                    financeDetails.addView(ProjectChartView(this,points,green,true),LinearLayout.LayoutParams(-1,dp(160)))
                    points.forEach{legend(financeDetails,it.label+": "+it.display,it.color)}
                }else financeDetails.addView(label(t(130)+" · "+t(15),14f))
                val eligible=availableEstimates.filter{it.currency==currency && estimateLines.any{line->line.estimateId==it.id}}
                if(eligible.isNotEmpty()){
                    financeDetails.addView(label(t(137),16f))
                    val choice=Spinner(this).apply{contentDescription=t(137);adapter=chartAdapter(listOf(t(138))+eligible.map{it.title+" · "+it.date})}
                    financeDetails.addView(choice,LinearLayout.LayoutParams(-1,-2))
                    val budget=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
                    financeDetails.addView(budget)
                    fun renderBudget(index:Int){
                        budget.removeAllViews()
                        val selected=eligible.getOrNull(index-1) ?: return
                        val plan=runCatching{EstimateMath.total(estimateLines.filter{it.estimateId==selected.id},currency).cost}.getOrNull() ?: return
                        budget.addView(label(t(139)+": "+money(plan)))
                        budget.addView(label(t(140)+": "+money(plan-data.expenses)))
                        if(plan.signum()>0){
                            val ratio=data.expenses.toDouble()/plan.toDouble()
                            progress(budget,t(130)+" / "+t(139)+": "+percent(ratio*100),ratio,if(ratio>1)red else green)
                        }
                    }
                    choice.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{
                        override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:View?,position:Int,id:Long){renderBudget(position)}
                        override fun onNothingSelected(parent:android.widget.AdapterView<*>?){budget.removeAllViews()}
                    }
                    val initial=if(eligible.size==1)1 else 0
                    choice.setSelection(initial);renderBudget(initial)
                }
                financeDetails.addView(label(t(130)+" · "+t(57),16f))
                if(data.week.any{it.second.signum()>0}){
                    bars(financeDetails,data.week.map{(date,value)->ProjectChartView.Point(date.format(formatter),value.toDouble(),money(value),green)},green)
                }else financeDetails.addView(label(t(15),14f))
                financeDetails.addView(label(t(141),12f))
                financeDetails.addView(button(t(128)){openModule(8,currency)})
            }
            currencyChoice.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{
                override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:View?,position:Int,id:Long){renderFinance(currencies[position])}
                override fun onNothingSelected(parent:android.widget.AdapterView<*>?){financeDetails.removeAllViews()}
            }
            val initial=currencies.indexOf(defaultCurrency()).coerceAtLeast(0)
            currencyChoice.setSelection(initial);renderFinance(currencies[initial])
        }
        val schedule=section(f,t(63))
        val total=chart.taskCounts.sum()
        if(total==0)schedule.addView(label(t(15))) else {
            val done=chart.taskCounts[3]
            strong(schedule,percent(done.toDouble()/total*100))
            schedule.addView(label(t(69)+": "+done+"/"+total))
            progress(schedule,t(69)+": "+done+"/"+total,done.toDouble()/total,green)
            for(i in listOf(3,1,0,2)){
                val n=chart.taskCounts[i]
                progress(schedule,t(66+i)+": "+n,n.toDouble()/total,listOf(gray,blue,amber,green)[i])
            }
            schedule.addView(label(t(279)+": "+chart.overdue).apply{if(chart.overdue>0)setTextColor(red)})
        }
        schedule.addView(button(t(63)){openModule(5)})
        val time=section(f,t(42)+" · "+t(57))
        if(chart.hours.any{it.second>0}){
            strong(time,WorkTime.formatDuration(chart.hours.sumOf{it.second}))
            bars(time,chart.hours.map{(date,minutes)->ProjectChartView.Point(date.format(formatter),minutes.toDouble(),WorkTime.formatDuration(minutes),blue)},blue)
        }else time.addView(label(t(15)))
        time.addView(button(t(42)){openModule(4)})
        val areas=projectAreas.filter{it.projectId==project.id}
        if(areas.isNotEmpty()){
            val areaSection=section(f,ProjectAreaLabels.get(language).areas)
            for(area in areas){
                areaSection.addView(label(area.name,17f).apply{setTypeface(null,Typeface.BOLD)})
                areaSection.addView(label(areaStatsText(area),14f))
            }
        }
        val safety=section(f,t(153))
        var hasSafety=false
        for(method in SafetyRules.methods){
            val history=SafetyRules.history(safetyRounds,safetyCounts,project.id,method).takeLast(52)
            val latest=history.lastOrNull{it.score.percent!=null} ?: continue
            hasSafety=true
            safety.addView(label(method,17f).apply{setTypeface(null,Typeface.BOLD)})
            strong(safety,percent(requireNotNull(latest.score.percent).toDouble()))
            safety.addView(label(latest.round.date,14f))
            safety.addView(SafetyTrendView(this,history),LinearLayout.LayoutParams(-1,dp(205)))
        }
        if(!hasSafety)safety.addView(label(t(15))) else safety.addView(label(t(184),12f))
        safety.addView(button(t(153)){openModule(9)})
        val scroll=ScrollView(this).apply{isFillViewport=true;addView(f)}
        val dialog=workDialog().setTitle(t(273)).setView(scroll).setPositiveButton(t(14),null).create()
        page=dialog
        dialog.show()
        dialog.window?.setLayout(dp(minOf(resources.configuration.screenWidthDp-24,720).coerceAtLeast(240)),-1)
    }

    private fun calendarPanel(){
        val panel=LinearLayout(this).apply{
            tag="site-home-calendar"
            orientation=LinearLayout.VERTICAL;setPanel(this)
            setPadding(dp(8),dp(8),dp(8),dp(8))
        }
        body.addView(panel,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})
        panel.addView(label(t(345),20f).apply{setTypeface(null,Typeface.BOLD)})
        val savedEvents=runCatching{SiteCalendar.read(this)}.getOrElse{
            panel.addView(label(t(18)));return
        }
        if(savedEvents.any{it.eligibleReminderMillis(System.currentTimeMillis())!=null})addCalendarReminderSettings(panel)
        val events=savedEvents.filter{it.linkKey==null}
        val linked=CalendarLinks.collect(tasks,purchases,purchaseDeliveries,safetyRounds,safetyFindings,
            handovers,handoverDefects,warranties,warrantyEvents,projectAreas,taskAreaIds)
        val locale=java.util.Locale.forLanguageTag(language)
        val month=calendarStart.coerceIn(java.time.YearMonth.of(1900,1),java.time.YearMonth.of(2100,12))
        calendarStart=month
        if(java.time.YearMonth.from(calendarDay)!=month)calendarDay=month.atDay(1)
        val format=java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy",locale)
        val today=LocalDate.now()
        val timeFormat=java.time.format.DateTimeFormatter.ofPattern("HH:mm",locale)
        val monthEvents=events.filter{java.time.YearMonth.from(it.date)==month}
            .sortedWith(compareBy<CalendarEvent>{it.date}.thenBy{it.time}.thenBy{it.id})
        // The Home agenda shows only direct calendar entries for today; linked deadlines stay in the grid and day dialog.
        val todayEvents=events.filter{it.date==today}.sortedWith(compareBy<CalendarEvent>{it.time}.thenBy{it.id})
        val monthLinked=linked.filter{java.time.YearMonth.from(it.date)==month}
        if(todayEvents.isNotEmpty()){
            panel.addView(label(t(56),16f).apply{setTypeface(null,Typeface.BOLD)})
            for(event in todayEvents){
                val summary=event.time.format(timeFormat)+" · "+event.title+
                    (if(event.reminderMinutes!=null)"  ◷" else "")
                panel.addView(editEntryButton(summary){calendarEventDialog(event)})
            }
        }
        val navigation=LinearLayout(this).apply{gravity=android.view.Gravity.CENTER_VERTICAL}
        navigation.addView(button("‹"){
            calendarStart=month.minusMonths(1);calendarDay=calendarStart.atDay(1);render()
        }.apply{isEnabled=month>java.time.YearMonth.of(1900,1)},LinearLayout.LayoutParams(dp(48),-2))
        navigation.addView(label(month.format(format),16f).apply{
            gravity=android.view.Gravity.CENTER;setTypeface(null,Typeface.BOLD)
        },LinearLayout.LayoutParams(0,-2,1f))
        navigation.addView(button("›"){
            calendarStart=month.plusMonths(1);calendarDay=calendarStart.atDay(1);render()
        }.apply{isEnabled=month<java.time.YearMonth.of(2100,12)},LinearLayout.LayoutParams(dp(48),-2))
        panel.addView(navigation)
        val firstDay=java.time.temporal.WeekFields.of(locale).firstDayOfWeek
        // Like MyNest, keep the full week visible and divide the available width
        // among seven columns. Preserve the date cells' vertical touch area.
        val grid=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            tag="site-home-calendar-grid"
        }
        val names=LinearLayout(this)
        for(j in 0..6)names.addView(label(firstDay.plus(j.toLong()).getDisplayName(java.time.format.TextStyle.SHORT,locale),12f).apply{
            gravity=android.view.Gravity.CENTER;setPadding(0,dp(2),0,dp(2))
        },LinearLayout.LayoutParams(0,-2,1f))
        grid.addView(names)
        val counts=(monthEvents.map{it.date}+monthLinked.map{it.date}).groupingBy{it}.eachCount()
        val offset=(month.atDay(1).dayOfWeek.value-firstDay.value+7)%7
        repeat((offset+month.lengthOfMonth()+6)/7){week->
            val row=LinearLayout(this)
            repeat(7){column->
                val n=week*7+column-offset+1
                val cellLayout=LinearLayout.LayoutParams(0,-2,1f).apply{setMargins(dp(1),dp(1),dp(1),dp(1))}
                if(n !in 1..month.lengthOfMonth())row.addView(View(this),cellLayout)
                else{
                    val day=month.atDay(n)
                    val selected=day==calendarDay
                    val count=counts[day] ?: 0
                    val cell=TextView(this).apply{
                        gravity=android.view.Gravity.CENTER;textSize=14f
                        text=n.toString()
                        maxLines=1
                        // Reserve the same marker space on every day, even without events.
                        val marker=GradientDrawable().apply{
                            shape=GradientDrawable.OVAL
                            setColor(if(count==0)Color.TRANSPARENT else if(selected)Color.WHITE else SiteSuiteStyle.ACCENT)
                            setBounds(0,0,dp(5),dp(5))
                        }
                        compoundDrawablePadding=dp(3)
                        setCompoundDrawables(null,null,null,marker)
                        setTextColor(if(selected)Color.WHITE else SiteSuiteStyle.INK)
                        if(selected || day==today)setTypeface(null,Typeface.BOLD)
                        minimumHeight=dp(SiteSuiteStyle.TOUCH)
                        setPadding(0,dp(4),0,dp(4))
                        background=background(if(selected)SiteSuiteStyle.ACCENT else if(day==today)SiteSuiteStyle.SELECTED else SiteSuiteStyle.CANVAS,6)
                        isClickable=true;isFocusable=true
                        contentDescription=day.toString()+if(count>0)" · "+t(347)+" "+count else ""
                        setOnClickListener{if(!busy){
                            calendarDay=day
                            calendarDayDialog(day,monthEvents.filter{it.date==day},monthLinked.filter{it.date==day})
                        }}
                    }
                    row.addView(cell,cellLayout)
                }
            }
            grid.addView(row,LinearLayout.LayoutParams(-1,-2))
        }
        panel.addView(grid,LinearLayout.LayoutParams(-1,-2))
        if(month!=java.time.YearMonth.from(today))panel.addView(button(t(56)){
            calendarDay=today;calendarStart=java.time.YearMonth.from(today);render()
        })
    }
    private fun calendarLinkedTitle(v:CalendarLinks.Deadline):String{
        val module=SiteNavigation.groups.flatMap{it.modules}.first{it.id==v.kind.module}
        val project=projects.find{it.id==v.projectId}?.name.orEmpty()
        val hasReminder=runCatching{SiteCalendar.read(this).any{it.linkKey==v.key}}.getOrDefault(false)
        return listOf("—",t(module.label),t(v.kind.label),v.title,project).filter{it.isNotBlank()}.joinToString(" · ")+(if(hasReminder)"  ◷" else "")
    }
    private fun calendarLinkedDialog(v:CalendarLinks.Deadline){
        if(busy)return
        val old=runCatching{SiteCalendar.read(this).firstOrNull{it.linkKey==v.key}}.getOrElse{
            Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return
        }
        val f=form()
        f.addView(label(v.date.toString()+" · "+calendarLinkedTitle(v)))
        val enabled=checkBox().apply{text=t(348);isChecked=old!=null;f.addView(this)}
        var time=old?.time ?: java.time.LocalTime.of(9,0)
        f.addView(fieldLabel(t(348)+" · "+t(352)))
        val clock=button(time.toString()){}
        // Keep displayed time synchronized with the picker selection.
        clock.setOnClickListener{
            android.app.TimePickerDialog(this,{_,h,m->time=java.time.LocalTime.of(h,m);clock.text=time.toString()},time.hour,time.minute,true).show()
        }
        f.addView(clock)
        val lead=field(f,349,(old?.reminderMinutes ?: 1440).toString()).apply{
            inputType=android.text.InputType.TYPE_CLASS_NUMBER;filters=arrayOf(android.text.InputFilter.LengthFilter(5))
        }
        clock.isEnabled=enabled.isChecked;lead.isEnabled=enabled.isChecked
        enabled.setOnCheckedChangeListener{_,checked->clock.isEnabled=checked;lead.isEnabled=checked}
        addCalendarReminderSettings(f)
        val dlg=workDialog().setTitle(t(348)).setView(ScrollView(this).apply{addView(f)})
            .setNegativeButton(t(14),null).setNeutralButton(t(SiteNavigation.groups.flatMap{it.modules}.first{it.id==v.kind.module}.label)){_,_->openCalendarLink(v)}
            .setPositiveButton(t(13),null).create()
        dlg.setOnShowListener{
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val minutes=lead.text.toString().toIntOrNull()
                if(enabled.isChecked && (minutes==null || minutes !in 0..43200)){invalid();return@setOnClickListener}
                val result=runCatching{
                    if(enabled.isChecked)SiteCalendar.save(this,LinkedReminder.event(v,projects.find{it.id==v.projectId}?.name.orEmpty(),language,time,requireNotNull(minutes)))
                    else old?.let{SiteCalendar.delete(this,it.id)}
                }
                if(result.isFailure){Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return@setOnClickListener}
                dlg.dismiss();render()
                if(enabled.isChecked && !SiteCalendar.notificationsAllowed(this))calendarNotificationSettings(true)
            }
        }
        dlg.show()
    }
    private fun openCalendarLink(v:CalendarLinks.Deadline){
        if(busy || projects.none{it.id==v.projectId})return
        personalSettingsOpen=false;pdfLayoutOpen=false;premiumPageOpen=false
        when(v.kind.module){
            1->{
                projects.firstOrNull{it.id==v.projectId}?.let{project->
                    projectAreas.firstOrNull{it.id==v.sourceId && it.projectId==project.id}
                        ?.let{projectAreaDialog(project,it)}
                }
                return
            }
            5->{taskProjectId=v.projectId;taskStatus=null;taskAreaFilter=null}
            9->{safetyProjectId=v.projectId;selectedSafetyId=v.parentId}
            10->{purchaseProjectId=v.projectId;selectedPurchaseId=v.parentId}
            11->{handoverProjectId=v.projectId;selectedHandoverId=v.parentId}
            12->{warrantyProjectId=v.projectId;selectedWarrantyId=v.parentId}
            else->return
        }
        screen=v.kind.module;render()
    }
    private fun calendarDayDialog(day:LocalDate,events:List<CalendarEvent>,linked:List<CalendarLinks.Deadline>){
        calendarDay=day
        if(events.isEmpty() && linked.isEmpty()){calendarEventDialog(null);return}
        val locale=java.util.Locale.forLanguageTag(language)
        val date=day.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL).withLocale(locale))
        val time=java.time.format.DateTimeFormatter.ofPattern("HH:mm",locale)
        val sorted=events.sortedWith(compareBy<CalendarEvent>{it.time}.thenBy{it.id})
        workDialog().setTitle(date)
            .setItems((sorted.map{it.time.format(time)+" · "+it.title}+linked.map(::calendarLinkedTitle)).toTypedArray()){_,index->
                if(index<sorted.size)calendarEventDialog(sorted[index]) else calendarLinkedDialog(linked[index-sorted.size])
            }.setPositiveButton(t(346)){_,_->calendarEventDialog(null)}
            .setNegativeButton(t(14),null).show()
    }
    private fun calendarEventDialog(old:CalendarEvent?){
        val f=form()
        val title=field(f,7,old?.title.orEmpty()).apply{filters=arrayOf(android.text.InputFilter.LengthFilter(200))}
        val date=dateField(f,12,(old?.date ?: calendarDay).toString())
        var time=old?.time ?: java.time.LocalTime.of(9,0)
        f.addView(fieldLabel(t(352)))
        val timeButton=Button(this).apply{
            SiteSuiteStyle.button(this)
            text=time.toString();isAllCaps=false
            setOnClickListener{
                android.app.TimePickerDialog(this@MainActivity,{_,h,m->
                    time=java.time.LocalTime.of(h,m);text=time.toString()
                },time.hour,time.minute,true).show()
            }
        }
        f.addView(timeButton)
        val notes=field(f,20,old?.notes.orEmpty(),true).apply{filters=arrayOf(android.text.InputFilter.LengthFilter(2000))}
        val enabled=checkBox().apply{text=t(348);isChecked=old?.reminderMinutes!=null}
        f.addView(enabled)
        val minutes=field(f,349,(old?.reminderMinutes ?: 30).toString()).apply{
            inputType=android.text.InputType.TYPE_CLASS_NUMBER
            filters=arrayOf(android.text.InputFilter.LengthFilter(5));isEnabled=enabled.isChecked
        }
        val presets=LinearLayout(this)
        val mf=android.icu.text.MeasureFormat.getInstance(java.util.Locale.forLanguageTag(language),android.icu.text.MeasureFormat.FormatWidth.SHORT)
        val choices=listOf(15 to android.icu.util.Measure(15,android.icu.util.MeasureUnit.MINUTE),
            60 to android.icu.util.Measure(1,android.icu.util.MeasureUnit.HOUR),
            1440 to android.icu.util.Measure(1,android.icu.util.MeasureUnit.DAY))
        for((value,measure) in choices)presets.addView(button(mf.format(measure)){
            enabled.isChecked=true;minutes.setText(value.toString())
        },LinearLayout.LayoutParams(0,-2,1f))
        f.addView(presets)
        addCalendarReminderSettings(f)
        enabled.setOnCheckedChangeListener{_,checked->minutes.isEnabled=checked}
        val titleText=t(if(old==null)346 else 347)
        val builder=workDialog()
            .setView(ScrollView(this).apply{addView(f)}).setNegativeButton(t(14),null).setPositiveButton(t(13),null)
        val config=resources.configuration
        if(config.screenWidthDp<=360 || config.fontScale>=1.3f){
            // A tall modal can hide the host bar on narrow screens. Keep the report
            // title intact and show the compact brand mark in the title area.
            builder.setCustomTitle(LinearLayout(this).apply{
                orientation=LinearLayout.VERTICAL
                setPaddingRelative(dp(24),dp(10),dp(24),dp(4))
                val brandSize=dp(SiteSuiteStyle.HEADER_ICON_DP)
                addView(headerBrandIcon(),LinearLayout.LayoutParams(brandSize,brandSize))
                addView(label(titleText,20f).apply{
                    setPaddingRelative(0,dp(2),0,0)
                    androidx.core.view.ViewCompat.setAccessibilityHeading(this,true)
                })
            })
        }else builder.setTitle(titleText)
        if(old!=null)builder.setNeutralButton(t(34),null)
        val dlg=builder.create()
        dlg.setOnShowListener{
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val day=runCatching{LocalDate.parse(date.text.toString())}.getOrNull()
                val lead=if(enabled.isChecked)minutes.text.toString().toIntOrNull() else null
                if(day==null || (enabled.isChecked && (lead==null || lead !in 0..43200))){invalid();return@setOnClickListener}
                val event=CalendarEvent(id=old?.id ?: java.util.UUID.randomUUID().toString(),title=title.text.toString().trim(),
                    date=day,time=time,notes=notes.text.toString().trim(),reminderMinutes=lead)
                if(!event.valid()){invalid();return@setOnClickListener}
                if(runCatching{SiteCalendar.save(this,event)}.isFailure){Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return@setOnClickListener}
                calendarDay=day
                val eventMonth=java.time.YearMonth.from(day)
                calendarStart=eventMonth
                dlg.dismiss();render()
                if(lead!=null && !SiteCalendar.notificationsAllowed(this))calendarNotificationSettings(true)
            }
            if(old!=null)dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{
                workDialog().setTitle(t(34)).setMessage(old.title).setNegativeButton(t(14),null).setPositiveButton(t(34)){_,_->
                    if(runCatching{SiteCalendar.delete(this,old.id)}.isSuccess){dlg.dismiss();render()}
                    else Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
                }.show()
            }
        }
        dlg.show()
    }
    private fun addModuleGroup(group:SiteNavigation.Group){
        body.addView(label(t(group.label),19f).apply{setTypeface(null,Typeface.BOLD);setPadding(dp(4),dp(16),dp(4),dp(4))})
        val columns=homeColumns()
        group.modules.chunked(columns).forEach{modules->
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
            modules.forEach{module->row.addView(navigationTile(module.id,module.label,projectScope=true),
                LinearLayout.LayoutParams(0,-1,1f).apply{setMargins(dp(3),dp(3),dp(3),dp(3))})}
            repeat(columns-modules.size){row.addView(View(this),LinearLayout.LayoutParams(0,1,1f))}
            body.addView(row,LinearLayout.LayoutParams(-1,-2))
        }
    }
    private fun headerBrandIcon()=ImageView(this).apply{
        setImageResource(R.drawable.site_launcher_art)
        scaleType=ImageView.ScaleType.FIT_CENTER
        contentDescription=applicationInfo.loadLabel(packageManager)
    }
    private fun renderWelcome() {
        // Keep greeting contrast independent of the artwork.
        fun welcomeLabel(value:String,size:Float)=TextView(this).apply{
            text=value;textSize=size;setTextColor(Color.rgb(28,48,44));setPadding(dp(4),dp(6),dp(4),dp(6))
        }
        val landscape=resources.configuration.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val content=LinearLayout(this).apply {
            orientation=if(landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity=android.view.Gravity.CENTER
        }
        val picture=ImageView(this).apply {
            setImageResource(R.drawable.sitewelcome)
            scaleType=ImageView.ScaleType.FIT_CENTER
            adjustViewBounds=true
            contentDescription="Tarkastus Site"
        }
        val controls=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            gravity=android.view.Gravity.CENTER
            setPadding(dp(12),dp(8),dp(12),dp(8))
        }
        val greeting=if(firstWelcome)t(150) else SiteProfile.greeting(language,java.time.LocalTime.now().hour,prefs.getString("profile_first_name","").orEmpty())
        val greetingView=welcomeLabel(greeting,23f).apply {
            gravity=android.view.Gravity.CENTER; setTypeface(null,Typeface.BOLD)
        }
        // The illustration fills the new artwork. Keep localized, scalable text outside it.
        if(landscape) content.addView(picture,LinearLayout.LayoutParams(0,-1,1f))
        else content.addView(picture,LinearLayout.LayoutParams(-1,0,1f))
        controls.addView(greetingView)
        if(firstWelcome){
            if(SiteReviewAccess.enabled())controls.addView(reviewEntry(),LinearLayout.LayoutParams(-1,-2))
            controls.addView(welcomeLabel(t(21),14f))
            controls.addView(Button(this).apply {
                text=Labels.names[language] ?: "English"
                isAllCaps=false
                setOnClickListener { chooseLanguage("ui_language",21) }
            },LinearLayout.LayoutParams(-1,-2))
            controls.addView(Button(this).apply {
                text=t(151); isAllCaps=false
                setOnClickListener {
                    // Legacy skip flag remains true for compatibility with existing logical backups.
                    if(!prefs.edit().putBoolean("onboarding_complete",true).putBoolean("skip_welcome",true).commit()){
                        Toast.makeText(this@MainActivity,t(18),Toast.LENGTH_LONG).show();return@setOnClickListener
                    }
                    firstWelcome=false;welcomeVisible=false
                    render()
                }
            },LinearLayout.LayoutParams(-1,-2))
        }
        val controlScroll=ScrollView(this).apply { addView(controls); isFillViewport=landscape }
        if(landscape) content.addView(controlScroll,LinearLayout.LayoutParams(0,-1,1f))
        else content.addView(controlScroll,LinearLayout.LayoutParams(-1,-2))
        root.addView(content,LinearLayout.LayoutParams(-1,0,1f))
    }
    private fun card(title: String, subtitle: String, editable:Boolean=false, action: () -> Unit):LinearLayout {
        val box = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(12),dp(8),dp(12),dp(8)); minimumHeight=dp(SiteSuiteStyle.TOUCH); SiteSuiteStyle.tile(this); isClickable=true; isFocusable=true; setOnClickListener { if(!busy) action() } }
        box.addView(label(title,18f).apply { setTypeface(null,Typeface.BOLD);if(editable)pencil(this) })
        if(subtitle.isNotBlank()) box.addView(label(subtitle))
        body.addView(box, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(8) })
        return box
    }
    private fun field(container:LinearLayout,key:Int,value:String="",multiline:Boolean=false):EditText=field(container,t(key),value,multiline)
    private fun field(container: LinearLayout, caption: String, value: String = "", multiline: Boolean = false): EditText {
        val id=View.generateViewId()
        container.addView(fieldLabel(caption).apply{labelFor=id})
        return EditText(this).apply {
            this.id=id;setText(value);setSingleLine(!multiline)
            if(multiline){minLines=3;gravity=android.view.Gravity.TOP or android.view.Gravity.START}
            styleInput(this)
            container.addView(this,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(6)})
        }
    }
    // A single calendar-only field preserves the existing ISO date format and TextWatchers.
    private fun dateField(container:LinearLayout,key:Int,value:String="",optional:Boolean=false):EditText {
        return field(container,key,value).apply {
            keyListener=null
            setTextIsSelectable(false)
            isCursorVisible=false
            showSoftInputOnFocus=false
            isLongClickable=false
            isFocusable=true
            isFocusableInTouchMode=false
            isClickable=true
            hint="—"
            setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,R.drawable.ic_suite_calendar,0)
            setOnClickListener {
                if(!isEnabled || busy)return@setOnClickListener
                val initial=runCatching{LocalDate.parse(text.toString())}.getOrDefault(LocalDate.now())
                val picker=android.app.DatePickerDialog(this@MainActivity,{_,y,m,d->
                    setText(LocalDate.of(y,m+1,d).toString())
                },initial.year,initial.monthValue-1,initial.dayOfMonth)
                picker.setTitle(t(key))
                picker.setButton(AlertDialog.BUTTON_NEGATIVE,t(14),null as android.content.DialogInterface.OnClickListener?)
                picker.setButton(AlertDialog.BUTTON_POSITIVE,t(13),picker)
                if(optional)picker.setButton(AlertDialog.BUTTON_NEUTRAL,t(235)){_,_->setText("")}
                picker.show()
            }
        }
    }
    private fun spinner(container: LinearLayout, key: Int, names: List<String>, selected: Int): Spinner {
        val id=View.generateViewId()
        container.addView(fieldLabel(t(key)).apply{labelFor=id})
        return Spinner(this).apply {
            this.id=id
            adapter=object:ArrayAdapter<String>(this@MainActivity,android.R.layout.simple_spinner_item,names){
                private fun style(row:View):View=row.apply{
                    minimumHeight=dp(SiteSuiteStyle.TOUCH)
                    if(this is TextView){
                        SiteSuiteStyle.text(this,16f)
                        setSingleLine(false);setPaddingRelative(dp(12),dp(8),dp(12),dp(8))
                    }
                }
                override fun getView(position:Int,convertView:View?,parent:android.view.ViewGroup)=
                    style(super.getView(position,convertView,parent))
                override fun getDropDownView(position:Int,convertView:View?,parent:android.view.ViewGroup)=
                    style(super.getDropDownView(position,convertView,parent))
            }.apply{setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)}
            setSelection(selected.coerceAtLeast(0));minimumHeight=dp(SiteSuiteStyle.TOUCH)
            container.addView(this,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(6)})
        }
    }
    private class DeleteBlocked : IllegalStateException()
    private data class DeleteRecord(val name:String,val attachments:Int=0,val delete:()->Int)

    private fun confirmRecordDeletion(target:DeleteRecord,editor:AlertDialog?=null) {
        if(busy || interceptOfflineWork())return
        val copy=RecordDeleteLabels.get(language)
        val message=listOf(copy.confirm,target.name.trim().take(240),
            if(target.attachments>0)copy.attachments+" ("+target.attachments+")" else "")
            .filter(String::isNotBlank).joinToString("\n\n")
        workDialog().setTitle(t(34)).setMessage(message).setNegativeButton(t(14),null)
            .setPositiveButton(t(34)){_,_->
                if(!busy && !interceptOfflineWork()){
                    editor?.dismiss()
                    refresh{
                        try { if(target.delete()!=1)throw DeleteBlocked() }
                        catch(_:android.database.sqlite.SQLiteConstraintException){throw DeleteBlocked()}
                    }
                }
            }.show()
    }

    private fun noTimerLink(id:String,project:Boolean):Boolean {
        fun links(timer:ShiftTimer)=if(project)timer.projectId==id else timer.workerId==id
        return ShiftTimerStore.read(this)?.let(::links)!=true && CrewTimerStore.read(this).members.none{links(it.timer)}
    }

    private fun dialog(title: Int, content: LinearLayout, remove:DeleteRecord?=null, saveCaption:String=t(13), save: () -> Boolean) {
        val scroll=ScrollView(this).apply { addView(content) }
        val builder=workDialog().setTitle(t(title)).setView(scroll).setNegativeButton(t(14),null).setPositiveButton(saveCaption,null)
        if(remove!=null)builder.setNeutralButton(t(34),null)
        val dlg=builder.create()
        dlg.setOnShowListener {
            if(remove!=null)dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{confirmRecordDeletion(remove,dlg)}
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (!busy && save()) {
                    if (busy) {
                        savingDialog = dlg
                        dlg.setCancelable(false)
                        dlg.setCanceledOnTouchOutside(false)
                        dlg.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                        dlg.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                    } else dlg.dismiss()
                }
            }
        }
        dlg.show()
        val width=resources.configuration.screenWidthDp
        if(width>=600)dlg.window?.setLayout(dp(minOf(width-32,680)),-2)
    }
    private fun form() = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(16),dp(8),dp(16),dp(8)) }
    private fun invalid(): Boolean { Toast.makeText(this,t(17),Toast.LENGTH_SHORT).show(); return false }
    private fun clientDialog(old: Client?) {
        val f=form(); val name=field(f,7,old?.name.orEmpty()); val contact=field(f,8,old?.contact.orEmpty())
        dialog(4,f,remove=old?.let{v->DeleteRecord(v.name){dao.deleteClient(v.id)}}) { val n=name.text.toString().trim(); val c=contact.text.toString().trim()
            if(n.isBlank()) invalid() else { refresh { if(old==null) dao.insertClient(Client(name=n,contact=c)) else check(dao.updateClient(old.copy(name=n,contact=c,modifiedAt=Instant.now().toString()))==1) }; true }
        }
    }
    private class WorkerSelection(private val selected:()->List<String>,val addAndSelect:(Worker)->Unit):()->List<String>{
        override fun invoke()=selected()
    }

    private fun workerPicker(container:LinearLayout,caption:Int,initial:Set<String>,eligible:List<Worker> = workers,
                             onChanged:()->Unit={}):WorkerSelection{
        val available=eligible.toMutableList()
        var ids=available.filter{it.id in initial}.map{it.id}
        fun summary()=t(caption)+" ("+ids.size+")"+available.filter{it.id in ids}
            .joinToString(", "){it.name}.takeIf{it.isNotBlank()}?.let{" · "+it}.orEmpty()
        val control=button(summary()){
            if(available.isEmpty()){
                workDialog().setTitle(t(caption)).setMessage(t(15)).setPositiveButton(t(14),null).show()
            }else{
                val draft=BooleanArray(available.size){available[it].id in ids}
                val names=available.map{listOf(it.name,it.employer).filter(String::isNotBlank).joinToString(" · ")}
                workDialog().setTitle(t(caption)).setMultiChoiceItems(names.toTypedArray(),draft){_,index,marked->draft[index]=marked}
                    .setNegativeButton(t(14),null).setPositiveButton(t(13)){_,_->
                        ids=available.filterIndexed{index,_->draft[index]}.map{it.id}
                        container.findViewWithTag<Button>("worker-selection").text=summary()
                        onChanged()
                    }.show()
            }
        }.apply{tag="worker-selection"}
        container.addView(control)
        return WorkerSelection({ids.toList()}){person->
            if(available.none{it.id==person.id})available.add(person)
            if(person.id !in ids)ids=ids+person.id
            control.text=summary()
            onChanged()
        }
    }
    private fun projectWorkerDialog(project:Project){
        val f=form()
        f.addView(label(project.name))
        val selected=workerPicker(f,43,projectWorkerIds[project.id].orEmpty().toSet())
        dialog(43,f){val ids=selected();refresh{dao.setProjectWorkers(project.id,ids)};true}
    }
    private fun areaStatsText(area:ProjectArea):String {
        val today=LocalDate.now()
        val stats=ProjectAreas.stats(area,tasks,shifts,taskAreaIds,shiftAreaIds,today)
        val due=area.dueDate?.let{date->
            t(178)+": "+date+if(!stats.complete && ProjectAreas.date(date)?.isBefore(today)==true)" · "+t(74) else ""
        }
        return listOfNotNull(due,t(69)+": "+stats.done+"/"+stats.total,t(74)+": "+stats.overdue,
            t(50)+": "+WorkTime.formatDuration(stats.minutes)).joinToString(" · ")
    }

    private fun projectAreaList(project:Project){
        val copy=ProjectAreaLabels.get(language)
        val f=form()
        lateinit var dlg:AlertDialog
        fun open(old:ProjectArea?){
            dlg.dismiss()
            projectAreaDialog(project,old)
        }
        f.addView(addEntryButton(copy.area){open(null)})
        for(area in projectAreas.filter{it.projectId==project.id}){
            f.addView(editEntryButton(area.name){open(area)})
            f.addView(label(areaStatsText(area),14f))
        }
        if(projectAreas.none{it.projectId==project.id})f.addView(label(t(15)))
        dlg=workDialog().setTitle(project.name+" · "+copy.areas)
            .setView(ScrollView(this).apply{addView(f)}).setPositiveButton(t(14),null).create()
        dlg.show()
    }

    private fun projectAreaDialog(project:Project,old:ProjectArea?){
        val f=form()
        f.addView(label(project.name))
        val name=field(f,ProjectAreaLabels.get(language).area,old?.name.orEmpty())
        val due=dateField(f,178,old?.dueDate.orEmpty(),optional=true)
        val remove=old?.let{area->DeleteRecord(area.name){
            if(CrewTimerStore.read(this).members.any{it.timer.areaId==area.id}) 0 else dao.deleteProjectArea(area.id)
        }}
        dialog(1,f,remove=remove) {
            val value=(old ?: ProjectArea(projectId=project.id,name="")).copy(
                name=name.text.toString().trim(),dueDate=due.text.toString().trim().ifBlank{null})
            if(!ProjectAreas.valid(value) || projectAreas.any{it.projectId==project.id && it.id!=value.id && it.name.equals(value.name,true)})invalid()
            else {refresh{dao.saveProjectArea(value,old!=null)};true}
        }
    }

    /** Project selector drives the optional area, clearing a stale cross-project selection. */
    private fun areaPicker(f:LinearLayout,projectSpinner:Spinner,sites:List<Project>,initial:String?,
                           projectChanged:()->Unit={},areaChanged:(String?)->Unit={}):()->String? {
        val copy=ProjectAreaLabels.get(language)
        var selected=initial
        fun choices()=projectAreas.filter{it.projectId==sites.getOrNull(projectSpinner.selectedItemPosition)?.id}
        fun valid()=selected?.takeIf{id->choices().any{it.id==id}}
        val control=button(""){}
        fun update(){
            val list=choices()
            selected=valid()
            control.visibility=if(list.isEmpty())View.GONE else View.VISIBLE
            control.text=copy.area+": "+(list.firstOrNull{it.id==selected}?.name ?: copy.wholeProject)
        }
        control.setOnClickListener{
            val list=choices()
            workDialog().setTitle(copy.area).setItems((listOf(copy.wholeProject)+list.map{it.name}).toTypedArray()){_,i->
                selected=list.getOrNull(i-1)?.id;update();areaChanged(selected)
            }.setNegativeButton(t(14),null).show()
        }
        f.addView(control)
        projectSpinner.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){update();projectChanged()}
            override fun onNothingSelected(parent:AdapterView<*>?){update();projectChanged()}
        }
        update()
        return ::valid
    }

    private fun areaFilter(projectId:String?,selected:String?,onChoice:(String?)->Unit){
        val areas=projectAreas.filter{it.projectId==projectId}
        if(areas.isEmpty())return
        val copy=ProjectAreaLabels.get(language)
        body.addView(button(copy.area+": "+(areas.firstOrNull{it.id==selected}?.name ?: t(31))){
            workDialog().setTitle(copy.area).setItems((listOf(t(31))+areas.map{it.name}).toTypedArray()){_,i->
                onChoice(areas.getOrNull(i-1)?.id);render()
            }.setNegativeButton(t(14),null).show()
        })
    }

    private fun projectDialog(old: Project?) {
        if(clients.isEmpty()) { Toast.makeText(this,t(16),Toast.LENGTH_LONG).show(); return }
        val f=form(); val c=spinner(f,0,clients.map{it.name},clients.indexOfFirst{it.id==old?.clientId}); val name=field(f,7,old?.name.orEmpty()); val street=field(f,9,old?.street.orEmpty()); val city=field(f,10,old?.city.orEmpty()); val country=field(f,11,old?.country ?: "FI")
        val selected=workerPicker(f,43,projectWorkerIds[old?.id].orEmpty().toSet())
        dialog(5,f,remove=old?.let{v->DeleteRecord(v.name){if(noTimerLink(v.id,true))dao.deleteProject(v.id) else 0}}) { val n=name.text.toString().trim(); val a=street.text.toString().trim(); val ct=city.text.toString().trim(); val co=country.text.toString().trim().uppercase(java.util.Locale.ROOT); val client=clients[c.selectedItemPosition].id
            if(n.isBlank() || !co.matches(Regex("[A-Z]{2}"))) invalid() else {
                val value=(old ?: Project(clientId=client,name=n)).copy(clientId=client,name=n,street=a,city=ct,country=co,modifiedAt=Instant.now().toString())
                val ids=selected()
                refresh{dao.saveProjectAndWorkers(value,old!=null,ids)};true
            }
        }
    }
    private fun diaryScreen() {
        body.addView(label(t(2),22f))
        body.addView(button(projects.find { it.id == diaryProjectId }?.name ?: t(31)) {
            val choices = listOf(t(31)) + projects.map { it.name + " · " + it.street }
            workDialog().setTitle(t(1)).setItems(choices.toTypedArray()) { _, i ->
                diaryProjectId = projects.getOrNull(i-1)?.id
                render()
            }.setNegativeButton(t(14),null).show()
        })
        body.addView(addEntryButton(t(6)) { diaryDialog(null) })
        body.addView(pdfAction(t(37)+" · "+t(36),diary.isNotEmpty()) { periodDialog() })
        val shown = diary.filter { diaryProjectId == null || it.projectId == diaryProjectId }
        if (shown.isEmpty()) body.addView(label(t(15)))
        val workerById=workers.associateBy{it.id}
        shown.forEach { d ->
            val crew=diaryWorkerIds[d.id].orEmpty().mapNotNull{workerById[it]?.name}.sorted()
            val summary = listOf(
                d.workPerformed, d.notes,
                (d.workerCount ?: crew.size.takeIf{it>0})?.let { t(25) + ": " + it }.orEmpty(),
                crew.takeIf{it.isNotEmpty()}?.joinToString(", ",prefix=t(43)+": ").orEmpty(),
                d.weather
            ).filter { it.isNotBlank() }.joinToString("\n")
            card(d.date + " · " + projects.find { it.id == d.projectId }?.name.orEmpty(), summary,editable=true) { diaryDialog(d) }
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            actions.addView(button(t(32) + " (" + photos.count { it.diaryId == d.id } + ")") { photoDialog(d.id) }, LinearLayout.LayoutParams(0,-2,1f))
            actions.addView(pdfAction() { generatePdf(listOf(d)) },LinearLayout.LayoutParams(0,-2,1f))
            body.addView(actions)
            body.addView(button(DiaryLinkLabels.title(language)){showDiaryLinks(d.projectId,d.date)})
        }
    }
    private fun showDiaryLinks(projectId:String,date:String){
        val day=runCatching{LocalDate.parse(date)}.getOrNull() ?: run{invalid();return}
        val links=DiaryLinks.day(projectId,day,shifts,tasks,purchases,purchaseDeliveries,safetyRounds,safetyFindings,checklistRuns,stockMoves)
        val f=form()
        f.addView(label(date+" · "+projects.find{it.id==projectId}?.name.orEmpty()))
        val sections=DiaryLinkReport.sections(links,workers,suppliers,language,DiaryLinkReport.Group.entries.toSet(),true)
        if(sections.isEmpty())f.addView(label(t(15)))
        for(section in sections){
            f.addView(fieldLabel(t(section.label)))
            section.rows.forEach{f.addView(label(it,14f))}
        }
        workDialog().setTitle(DiaryLinkLabels.title(language)).setView(ScrollView(this).apply{addView(f)})
            .setPositiveButton(t(13),null).show()
    }
    private fun diaryDialog(old: DiaryEntry?) {
        if(projects.isEmpty()) { Toast.makeText(this,t(16),Toast.LENGTH_LONG).show(); return }
        val f=form()
        val p=spinner(f,1,projects.map { it.name + " · " + it.street },projects.indexOfFirst { it.id == (old?.projectId ?: diaryProjectId) })
        val date=dateField(f,12,old?.date ?: LocalDate.now().toString())
        f.addView(button(DiaryLinkLabels.title(language)){
            projects.getOrNull(p.selectedItemPosition)?.let{showDiaryLinks(it.id,date.text.toString())}
        })
        val weather=field(f,24,old?.weather.orEmpty())
        val selectedWorkers=workerPicker(f,43,diaryWorkerIds[old?.id].orEmpty().toSet())
        val workers=field(f,25,old?.workerCount?.toString().orEmpty()).apply { inputType=android.text.InputType.TYPE_CLASS_NUMBER }
        val responsible=field(f,30,old?.responsible.orEmpty())
        val work=field(f,26,old?.workPerformed.orEmpty(),true)
        val deliveries=field(f,27,old?.deliveries.orEmpty(),true)
        val interruptions=field(f,28,old?.interruptions.orEmpty(),true)
        val safety=field(f,29,old?.safety.orEmpty(),true)
        val notes=field(f,20,old?.notes.orEmpty(),true)
        dialog(6,f,remove=old?.let{v->DeleteRecord(v.date+" · "+v.notes,photos.count{it.diaryId==v.id}){dao.deleteDiaryRecord(v.id)}}) {
            val d=date.text.toString().trim()
            val n=notes.text.toString().trim()
            val w=work.text.toString().trim()
            val workerText=workers.text.toString().trim()
            val count=workerText.toIntOrNull()
            val project=projects[p.selectedItemPosition].id
            val we=weather.text.toString().trim()
            val re=responsible.text.toString().trim()
            val de=deliveries.text.toString().trim()
            val it=interruptions.text.toString().trim()
            val sa=safety.text.toString().trim()
            val workerIds=selectedWorkers()
            val countForValidation=workerText.ifBlank{workerIds.size.takeIf{it>0}?.toString().orEmpty()}
            if (!DiaryValidation.valid(d,countForValidation,listOf(n,w,we,re,de,it,sa))) invalid()
            else {
                val entry=(old ?: DiaryEntry(projectId=project,date=d,notes=n)).copy(
                    projectId=project,date=d,notes=n,weather=we,workerCount=count,responsible=re,
                    workPerformed=w,deliveries=de,interruptions=it,safety=sa,modifiedAt=Instant.now().toString()
                )
                refresh { dao.saveDiaryAndWorkers(entry,old!=null,workerIds) }
                true
            }
        }
    }
    private fun clearPhotoTarget(target:Int) {
        when(target){
            101->pendingDiaryId=null
            103->pendingReceiptId=null
            104->{pendingScanProjectId=null;pendingScanCurrency=null}
            105->{pendingSafetyFinding=null;pendingSafetyPhase=null}
            106->{pendingWarrantyEvent=null;pendingWarrantyPhase=null}
            112->{pendingHandoverDefect=null;pendingHandoverPhase=null}
            PhotoCapture.DEFECT->pendingSiteDefect=null
        }
    }
    private fun choosePhotoSource(target:Int) {
        require(target in PhotoCapture.targets)
        workDialog().setTitle(t(33)).setItems(SitePhotoSources.labels(language)){_,index->
            if(busy){clearPhotoTarget(target);return@setItems}
            when(SitePhotoSource.entries[index]){
                SitePhotoSource.CAMERA -> {
                    var file:File?=null
                    try{
                        file=PhotoCapture.newFile(this)
                        pendingCameraName=file.name;pendingCameraTarget=target
                        startActivityForResult(PhotoCapture.intent(PhotoCapture.uri(this,file)),PhotoCapture.REQUEST)
                    }catch(e:Exception){
                        file?.let{PhotoCapture.cleanup(this,it)}
                        pendingCameraName=null;pendingCameraTarget=0;clearPhotoTarget(target)
                        Toast.makeText(this,t(286),Toast.LENGTH_LONG).show()
                    }
                }
                SitePhotoSource.GALLERY -> pickGallery(target)
                SitePhotoSource.FILES -> pickImageFiles(target)
            }
        }.setNegativeButton(t(14)){_,_->clearPhotoTarget(target)}.setOnCancelListener{clearPhotoTarget(target)}.show()
    }
    private fun pickGallery(request:Int) {
        if(workRestricted())return
        if(!sharedWorkspaceAllowed()){pickImageFiles(request);return}
        for(intent in SitePhotoSources.galleryIntents()){
            try{startActivityForResult(intent,request);return}
            catch(e:android.content.ActivityNotFoundException){continue}
            catch(e:Exception){break}
        }
        clearPhotoTarget(request)
        Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
    }
    private fun pickImageFiles(request:Int) {
        if(workRestricted())return
        try{
            val intent=SitePhotoSources.filesIntent()
            startActivityForResult(if(sharedWorkspaceAllowed())intent else SiteLocalDocuments.restrict(this,intent),request)
        }
        catch(e:Exception){clearPhotoTarget(request);Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
    }
    private fun handlePhotoResult(target:Int,uri:Uri?,cameraFile:File?) {
        val id=when(target){101->pendingDiaryId;103->pendingReceiptId;104->pendingScanProjectId;105->pendingSafetyFinding;106->pendingWarrantyEvent;112->pendingHandoverDefect;PhotoCapture.DEFECT->pendingSiteDefect;else->null}
        val extra=when(target){104->pendingScanCurrency;105->pendingSafetyPhase;106->pendingWarrantyPhase;112->pendingHandoverPhase;else->null}
        clearPhotoTarget(target)
        if(id==null || uri==null || (target in setOf(104,105,106,112) && extra==null)){
            cameraFile?.let{PhotoCapture.cleanup(this,it)}
            Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return
        }
        // Queue behind initial loading if the activity was recreated while the picker was open.
        photoImportInFlight=true;busy=true
        worker.execute{
            val loaded=runCatching{DiaryPhotoCodec.read(contentResolver,uri)}
            cameraFile?.let{PhotoCapture.cleanup(this,it)}
            if(target==104){
                val bytes=loaded.getOrNull()
                val recognized=bytes?.let{runCatching{ReceiptOcr.read(it)}.getOrNull()}
                val proposal=recognized?.let{ReceiptParser.parse(it)}
                runOnUiThread{
                    photoImportInFlight=false;busy=false
                    if(isDestroyed || isFinishing)return@runOnUiThread
                    val project=projects.find{it.id==id}
                    if(project==null || bytes==null){Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return@runOnUiThread}
                    if(recognized.isNullOrBlank())Toast.makeText(this,t(147),Toast.LENGTH_LONG).show()
                    financialDialog(project,null,bytes,proposal,recognized,extra)
                }
            }else{
                val result=loaded.mapCatching{jpeg->
                    when(target){
                        101->dao.addDiaryPhoto(DiaryPhoto(diaryId=id,jpeg=jpeg))
                        103->dao.addReceipt(ReceiptImage(entryId=id,jpeg=jpeg))
                        105->dao.addSafetyPhoto(SafetyPhoto(findingId=id,phase=requireNotNull(extra),jpeg=jpeg))
                        106->dao.addWarrantyPhoto(WarrantyPhoto(eventId=id,phase=requireNotNull(extra),jpeg=jpeg))
                        112->dao.addHandoverPhoto(HandoverPhoto(defectId=id,phase=requireNotNull(extra),jpeg=jpeg))
                        PhotoCapture.DEFECT->dao.addSiteDefectPhoto(SiteDefectPhoto(defectId=id,jpeg=jpeg))
                        else->error("Unsupported photo target")
                    }
                }
                runOnUiThread{
                    photoImportInFlight=false;busy=false
                    if(isDestroyed || isFinishing)return@runOnUiThread
                    if(result.isFailure)Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
                    refresh()
                }
            }
        }
    }
    private fun photoDialog(id: String) {
        val existing = photos.filter { it.diaryId == id }
        val choices = listOf(t(33)) + existing.mapIndexed { i,_ -> t(32) + " " + (i+1) }
        workDialog().setTitle(t(32)).setItems(choices.toTypedArray()) { _,index ->
            if(index==0) {
                if(existing.size>=100) { Toast.makeText(this,t(18),Toast.LENGTH_LONG).show(); return@setItems }
                pendingDiaryId=id
                choosePhotoSource(101)
            } else showPhoto(existing[index-1])
        }.setNegativeButton(t(14),null).show()
    }
    private fun clearMarkupDraft(){
        markupDraftName?.let{PhotoDraft.delete(cacheDir,it)}
        markupDraftName=null;markupKind=null;markupId=null;markupView=null
    }
    private fun editPhoto(kind:String,id:String,draftName:String?=null) {
        if(busy)return
        busy=true
        worker.execute{
            val result=runCatching{
                val bytes=PhotoMarkupRenderer.original(dao,kind,id)
                val saved=dao.photoMarkup(kind,id)?.let{PhotoMarks.decode(it.marks)}.orEmpty()
                val marks=if(draftName==null)saved else PhotoDraft.read(cacheDir,draftName)
                Triple(StoredPhoto.decode(bytes),marks,saved)
            }
            runOnUiThread{
                busy=false
                if(isDestroyed || isFinishing){result.getOrNull()?.first?.recycle();return@runOnUiThread}
                result.onSuccess{(bitmap,marks,saved)->
                    markupDraftName=draftName ?: PhotoDraft.newName();markupKind=kind;markupId=id
                    val f=form()
                    val tools=PhotoMarks.tools+listOf("pan","select")
                    val tool=spinner(f,288,listOf(t(289),t(290),t(291),t(292),t(293),t(294),t(295),t(302)),0)
                    val view=PhotoMarkupView(this,bitmap,marks)
                    markupView=view
                    view.contentDescription=t(287)
                    view.onRejected={Toast.makeText(this,t(17),Toast.LENGTH_SHORT).show()}
                    tool.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{
                        override fun onItemSelected(parent:android.widget.AdapterView<*>?,v:View?,position:Int,id:Long){view.tool=tools[position]}
                        override fun onNothingSelected(parent:android.widget.AdapterView<*>?){}
                    }
                    val colors=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
                    PhotoMarks.colors.forEachIndexed{i,c->
                        colors.addView(Button(this).apply{
                            text="●";setTextColor(c);setBackgroundColor(if(c==Color.WHITE)Color.DKGRAY else Color.rgb(226,232,229))
                            contentDescription=t(296)+" "+(i+1);setOnClickListener{view.color=c;alpha=0.65f;for(j in 0 until colors.childCount)if(colors.getChildAt(j)!==this)colors.getChildAt(j).alpha=1f}
                        },LinearLayout.LayoutParams(0,dp(48),1f))
                    }
                    f.addView(label(t(296),14f));f.addView(colors)
                    f.addView(label(t(297),14f))
                    val widthBar=SeekBar(this).apply{max=18;progress=3;setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                        override fun onProgressChanged(bar:SeekBar?,p:Int,user:Boolean){view.lineWidth=0.002f+p*0.002f}
                        override fun onStartTrackingTouch(bar:SeekBar?){};override fun onStopTrackingTouch(bar:SeekBar?){}
                    })}
                    f.addView(widthBar)
                    val text=field(f,294,"").apply{filters=arrayOf(android.text.InputFilter.LengthFilter(120))}
                    text.addTextChangedListener(object:android.text.TextWatcher{
                        override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
                        override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){view.caption=s?.toString().orEmpty()}
                        override fun afterTextChanged(s:android.text.Editable?){}
                    })
                    f.addView(label(t(298),14f))
                    val zoomBar=SeekBar(this).apply{max=60;setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                        override fun onProgressChanged(bar:SeekBar?,p:Int,user:Boolean){if(user)view.setZoom(1f+p*0.05f)}
                        override fun onStartTrackingTouch(bar:SeekBar?){};override fun onStopTrackingTouch(bar:SeekBar?){}
                    })}
                    f.addView(zoomBar);view.onZoom={zoomBar.progress=((it-1f)*20).toInt().coerceIn(0,60)}
                    val selectedLabel=label(t(303),14f)
                    val editRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
                    val apply=button(t(304)){view.updateSelected(view.color,view.lineWidth,text.text.toString())}
                    val remove=button(t(34)){view.deleteSelected()}
                    apply.isEnabled=false;remove.isEnabled=false
                    editRow.addView(apply,LinearLayout.LayoutParams(0,-2,1f));editRow.addView(remove,LinearLayout.LayoutParams(0,-2,1f))
                    view.onSelection={m->
                        apply.isEnabled=m!=null;remove.isEnabled=m!=null
                        selectedLabel.text=if(m==null)t(303)else t(302)+" · "+t(289+PhotoMarks.tools.indexOf(m.tool))
                        if(m!=null){view.color=m.color;view.lineWidth=m.width;widthBar.progress=((m.width-0.002f)/0.002f).toInt().coerceIn(0,18);text.setText(m.text)}
                    }
                    f.addView(selectedLabel);f.addView(editRow)
                    f.addView(button(t(302)){
                        val rows=view.values()
                        if(rows.isEmpty()){Toast.makeText(this,t(15),Toast.LENGTH_SHORT).show();return@button}
                        workDialog().setTitle(t(302)).setItems(rows.mapIndexed{i,m->(i+1).toString()+" · "+t(289+PhotoMarks.tools.indexOf(m.tool))+" "+m.text}.toTypedArray()){_,i->tool.setSelection(7);view.select(i)}.show()
                    })
                    val actions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
                    actions.addView(button(t(299)){view.undo()},LinearLayout.LayoutParams(0,-2,1f))
                    actions.addView(button(t(300)){view.redo()},LinearLayout.LayoutParams(0,-2,1f))
                    f.addView(actions)
                    f.addView(view,LinearLayout.LayoutParams(-1,dp(if(resources.configuration.screenWidthDp>=600)420 else 310)))
                    f.addView(label(t(301),14f))
                    val dlg=workDialog().setTitle(t(287)).setView(ScrollView(this).apply{addView(f)})
                        .setNegativeButton(t(14),null).setPositiveButton(t(13),null).create()
                    dlg.setCancelable(false);dlg.setCanceledOnTouchOutside(false)
                    dlg.setOnDismissListener{if(markupView===view)markupView=null;bitmap.recycle()}
                    dlg.show()
                    dlg.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener{
                        fun discard(){clearMarkupDraft();dlg.dismiss()}
                        if(view.values()==saved)discard()
                        else workDialog().setTitle(t(305)).setMessage(t(306)).setNegativeButton(t(14),null).setPositiveButton(t(305)){_,_->discard()}.show()
                    }
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                        if(busy)return@setOnClickListener
                        val data=runCatching{PhotoMarks.encode(view.values())}.getOrElse{invalid();return@setOnClickListener}
                        val name=requireNotNull(markupDraftName)
                        if(runCatching{PhotoDraft.write(cacheDir,name,view.values())}.isFailure){Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return@setOnClickListener}
                        busy=true;dlg.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=false;dlg.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled=false
                        worker.execute{
                            val write=runCatching{dao.savePhotoMarkup(kind,id,data)}
                            runOnUiThread{
                                busy=false
                                if(isDestroyed || isFinishing)return@runOnUiThread
                                if(write.isSuccess){clearMarkupDraft();dlg.dismiss();refresh()}
                                else{dlg.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=true;dlg.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled=true;Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
                            }
                        }
                    }
                    if(resources.configuration.screenWidthDp>=600)dlg.window?.setLayout(dp(minOf(resources.configuration.screenWidthDp-24,800)),-1)
                }.onFailure{clearMarkupDraft();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun showPhoto(info: DiaryPhotoInfo) {
        busy=true
        worker.execute {
            val result=runCatching { PhotoMarkupRenderer.renderBitmap(dao,"diary",info.id) }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing) { result.getOrNull()?.recycle(); return@runOnUiThread }
                result.onSuccess { bitmap ->
                    val img=ImageView(this).apply { setImageBitmap(bitmap); adjustViewBounds=true; maxHeight=dp(420); contentDescription=t(32) }
                    val dialog=workDialog().setTitle(t(32)).setView(img).setNegativeButton(t(14),null).setPositiveButton(t(287)){_,_->editPhoto("diary",info.id)}
                        .setNeutralButton(t(34)) { _,_ -> workDialog().setMessage(t(35)).setNegativeButton(t(14),null).setPositiveButton(t(34)) { _,_ -> refresh { check(dao.deletePhoto(info.id,info.diaryId)==1) } }.show() }.create()
                    dialog.setOnDismissListener { img.setImageDrawable(null); bitmap.recycle() }
                    dialog.show()
                }.onFailure { Toast.makeText(this,t(18),Toast.LENGTH_LONG).show() }
            }
        }
    }
    @Deprecated("Activity result API compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==SiteBiometric.CREDENTIAL_REQUEST){
            val verifiedAction=credentialSuccess
            credentialSuccess=null
            if(resultCode==RESULT_OK && !isFinishing && !isDestroyed)verifiedAction?.invoke()
            return
        }
        if(locked()){
            pendingLockedResults+=Triple(requestCode,resultCode,data)
            return
        }
        handleActivityResult(requestCode,resultCode,data)
    }
    private fun sitePhotoAccess(uri:Uri)=sharedWorkspaceAllowed() || SitePdfDestination.isLocalDestination(uri) ||
        (uri.scheme=="content" && uri.authority=="${packageName}.camera")
    private fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if(requestCode==1901 || requestCode==1902){
            if(resultCode==RESULT_OK && !workRestricted())data?.data?.takeIf(::sitePhotoAccess)?.let{saveProfileImage(if(requestCode==1901)"logo" else "signature",it)}
            return
        }
        if(requestCode==PhotoCapture.REQUEST) {
            val name=pendingCameraName;val target=pendingCameraTarget
            pendingCameraName=null;pendingCameraTarget=0
            val file=name?.takeIf{PhotoCapture.validName(it)}?.let{runCatching{PhotoCapture.file(this,it)}.getOrNull()}
            if(target in PhotoCapture.targets && file!=null && !workRestricted() && resultCode==RESULT_OK && file.length() in 1L..64L*1024*1024) {
                val uri=runCatching{PhotoCapture.uri(this,file)}.getOrNull()
                handlePhotoResult(target,uri,file)
            } else {
                file?.let{PhotoCapture.cleanup(this,it)}
                if(target in PhotoCapture.targets)clearPhotoTarget(target)
                if(resultCode==RESULT_OK)Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
            }
            return
        }
        if(requestCode in PhotoCapture.targets){
            val photo=data?.data?.takeIf(::sitePhotoAccess)
            if(resultCode==RESULT_OK && photo!=null && !workRestricted())handlePhotoResult(requestCode,photo,null)
            else clearPhotoTarget(requestCode)
            return
        }
        if(requestCode==WorkspaceAccess.SHARED_FOLDER_REQUEST) finishSharedFolderPicker(resultCode,data)
        if(requestCode==110 && resultCode==RESULT_OK) data?.data?.let{restoreSiteBackup(it)}
        if(requestCode==WorkspaceAccess.PRIVATE_BACKUP_REQUEST){
            val authorization=pendingPrivateBackupAuthorization
            pendingPrivateBackupAuthorization=null
            if(resultCode==RESULT_OK && authorization!=null)data?.data?.let{connectPrivateBackup(it,data.flags,authorization)}
            return
        }
        if(requestCode==SitePdfDestination.REQUEST) finishSharedPdfSave(resultCode,data)
        if(requestCode==102) {
            cancelReportInterstitial()
            val name=pendingPdf; pendingPdf=null
            val exportName=pendingExportName; pendingExportName=null
            val uri=data?.data
            if(name!=null && name.matches(Regex("(diary|time|tasks|estimate|offer|change|finance|safety|purchase|handover|warranty|shared|checklist)-[a-f0-9-]+[.](pdf|xlsx)|(bundle|tep|backup)-[a-f0-9-]+[.]zip|backup-[a-f0-9-]+[.]tsbackup|drive-preview-[0-9]+[.]pdf"))) {
                val file=File(cacheDir,name)
                val privateBackup=SitePrivateBackupAccess.isBackupExport(name)
                if(workRestricted() || privateBackup && !hasLocalBackupPremium()){file.delete();return}
                if(resultCode==RESULT_OK && uri!=null) {
                    busy=true
                    worker.execute {
                        val result=runCatching {
                            require(file.isFile)
                            check(!workRestricted())
                            if(file.extension=="pdf" || !sharedWorkspaceAllowed())require(SitePdfDestination.isLocalDestination(uri))
                            if(privateBackup)require(SitePrivateBackupAccess.mayWriteDeviceCopy(hasLocalBackupPremium(),uri))
                            requireNotNull(contentResolver.openOutputStream(uri,"wt")).use { out -> file.inputStream().use { it.copyTo(out) } }
                            val actual=requireNotNull(contentResolver.openInputStream(uri)).use { DiaryPhotoCodec.digest(it) }
                            check(actual==file.inputStream().use { DiaryPhotoCodec.digest(it) })
                        }
                        if(result.isSuccess) file.delete()
                        runOnUiThread {
                            busy=false
                            if(!isDestroyed && !isFinishing) {
                                if(result.isSuccess) {
                                    Toast.makeText(this,if(file.name.startsWith("backup-"))BackupLabels.saved(language) else t(when(file.extension){"xlsx"->61;"zip"->234;else->41}),Toast.LENGTH_SHORT).show()
                                    if(reportInterstitial.completedLocalExport(file.name, screen, mayShowReportInterstitial(), android.os.SystemClock.elapsedRealtime()))
                                        ads.prepareReportInterstitial(::mayShowReportInterstitial)
                                }
                                else { Toast.makeText(this,t(18),Toast.LENGTH_LONG).show(); if(file.isFile) reopenExport(file,exportName) }
                            }
                        }
                    }
                } else if(file.isFile) reopenExport(file,exportName)
            }
        }
    }
    private fun periodDialog() {
        val selected=projects.find { it.id==diaryProjectId }
        if(projects.isEmpty()) { Toast.makeText(this,t(16),Toast.LENGTH_LONG).show(); return }
        val f=form(); val p=spinner(f,1,projects.map { it.name+" · "+it.street },projects.indexOfFirst { it.id==selected?.id })
        val from=dateField(f,38,LocalDate.now().withDayOfMonth(1).toString())
        val to=dateField(f,39,LocalDate.now().toString())
        dialog(37,f) {
            val start=runCatching { LocalDate.parse(from.text.toString()) }.getOrNull()
            val end=runCatching { LocalDate.parse(to.text.toString()) }.getOrNull()
            if(start==null || end==null || start.isAfter(end)) invalid()
            else {
                val project=projects[p.selectedItemPosition].id
                val records=diary.filter { it.projectId==project && !LocalDate.parse(it.date).isBefore(start) && !LocalDate.parse(it.date).isAfter(end) }
                if(records.isEmpty()) { Toast.makeText(this,t(15),Toast.LENGTH_LONG).show(); false }
                else { generatePdf(records); true }
            }
        }
    }
    private fun generatePdf(records: List<DiaryEntry>) {
        if(busy || records.isEmpty())return
        val f=form()
        f.addView(label(DiaryLinkLabels.title(language),18f))
        f.addView(label(t(231),14f))
        val choices=DiaryLinkReport.Group.entries.associateWith{group->
            checkBox().apply{text=t(group.label);isChecked=false;f.addView(this)}
        }
        val hasDiaryWorkers=records.any{diaryWorkerIds[it.id].orEmpty().isNotEmpty()}
        val names=checkBox().apply{text=t(43);isChecked=false;isEnabled=hasDiaryWorkers;f.addView(this)}
        choices.getValue(DiaryLinkReport.Group.TIME).setOnCheckedChangeListener{_,checked->
            names.isEnabled=checked || hasDiaryWorkers
            if(!names.isEnabled)names.isChecked=false
        }
        workDialog().setTitle(t(338)).setView(ScrollView(this).apply{addView(f)})
            .setNegativeButton(t(14),null).setPositiveButton(t(151)){_,_->
                val selected=choices.filterValues{it.isChecked}.keys.toSet()
                val includeNames=names.isChecked
                withPdfLanguage{chosen->generatePdf(records,chosen,selected,includeNames)}
            }.show()
    }
    private fun generatePdf(records: List<DiaryEntry>,language:String,selected:Set<DiaryLinkReport.Group>,includeNames:Boolean) {
        val project=projects.find { it.id==records.firstOrNull()?.projectId } ?: return
        val client=clients.find { it.id==project.clientId }
        val file=File(cacheDir,"diary-"+java.util.UUID.randomUUID()+".pdf")
        val exportName = SiteExportName.create(project.name, Labels.text(language,2), SiteExportName.singleDay(records.map { it.date }, LocalDate.now()))
        // Freeze the source lists at export start. Both pagination passes use identical text.
        val sourceShifts=shifts;val sourceTasks=tasks;val sourcePurchases=purchases
        val sourceDeliveries=purchaseDeliveries;val sourceRounds=safetyRounds;val sourceFindings=safetyFindings
        val sourceWorkers=workers;val sourceSuppliers=suppliers
        val sourceChecklists=checklistRuns;val sourceStock=stockMoves
        busy=true
        worker.execute {
            val result=runCatching {
                val linked=if(selected.isEmpty())emptyMap() else records.map{it.date}.distinct().associateWith{date->
                    val day=DiaryLinks.day(project.id,LocalDate.parse(date),sourceShifts,sourceTasks,sourcePurchases,
                        sourceDeliveries,sourceRounds,sourceFindings,sourceChecklists,sourceStock)
                    DiaryLinkReport.sections(day,sourceWorkers,sourceSuppliers,language,selected,includeNames)
                }.filterValues{it.isNotEmpty()}
                DiaryPdf.write(file,project,client,records,language,dao,PdfProfile.read(prefs,language),linked,includeWorkerNames=includeNames)
            }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing) { file.delete(); return@runOnUiThread }
                savingDialog?.dismiss(); savingDialog=null
                if(result.isSuccess) previewPdf(file,exportName=exportName)
                else { file.delete(); Toast.makeText(this,t(18),Toast.LENGTH_LONG).show() }
            }
        }
    }
    private fun previewPdf(
        file: File, allowSave:Boolean=true, sharedName:String?=null, exportName:String?=null,
        allowed:()->Boolean={true},
    ) {
        if(workRestricted()){file.delete();showOrHideOfflineGate();return}
        val suggestedName=SiteExportName.pdfCopy(sharedName ?: exportName ?: "Tarkastus.pdf")
        var index=0
        var count=0
        var bitmap:Bitmap?=null
        var loading=false
        var closed=false
        var keep=false
        var transferring=false
        fun transfer(active:Boolean){
            transferring=active
            if(closed && !active && !keep && !loading)file.delete()
        }
        val f=form()
        val status=label(t(19))
        val image=ZoomablePdfPageView(this).apply{contentDescription=t(36)}
        val nav=LinearLayout(this)
        val previous=Button(this).apply{text="‹";contentDescription="‹";SiteSuiteStyle.button(this,compact=true)}
        val next=Button(this).apply{text="›";contentDescription="›";SiteSuiteStyle.button(this,compact=true)}
        nav.addView(previous,LinearLayout.LayoutParams(0,-2,1f));nav.addView(status,LinearLayout.LayoutParams(0,-2,1f));nav.addView(next,LinearLayout.LayoutParams(0,-2,1f))
        f.addView(nav)
        f.addView(label(android.text.format.Formatter.formatFileSize(this,file.length()),14f))
        f.addView(image,LinearLayout.LayoutParams(-1,dp((resources.configuration.screenHeightDp*.56f).toInt().coerceIn(160,640))))
        fun shareCurrentPdf(){
            if(busy || loading || transferring || count==0 || !allowed() || workRestricted())return
            transfer(true);busy=true
            worker.execute{
                val result=runCatching { CommonDrivePdf.shareIntent(this,file,suggestedName) }
                runOnUiThread{
                    busy=false;transfer(false)
                    if(!closed && !isDestroyed && !isFinishing && allowed() && !workRestricted()){
                        val launched=result.mapCatching{ startActivity(Intent.createChooser(it,null)) }
                        if(launched.isFailure)Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        val dialog=workDialog().setTitle(t(36)).setView(ScrollView(this).apply{addView(f)})
            .setNegativeButton(t(14),null).apply{
                if(allowSave){
                    setPositiveButton(t(40),null)
                    setNeutralButton(CommonDrivePdf.shareLabel(language),null)
                }
            }.create()
        fun controls(){
            previous.isEnabled=!loading && index>0
            next.isEnabled=!loading && index+1<count
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled=!loading && count>0
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.isEnabled=!loading && count>0
        }
        fun go(requested:Int){
            if(closed || loading || transferring || requested<0 || (count>0 && requested>=count))return
            loading=true;status.text=t(19);controls()
            worker.execute{
                val result=runCatching{PdfPreviewPage.read(file,requested)}
                runOnUiThread{
                    loading=false
                    if(closed || isDestroyed || isFinishing){
                        result.getOrNull()?.bitmap?.recycle();if(!keep)file.delete();return@runOnUiThread
                    }
                    result.onSuccess{page->
                        image.bind(page.bitmap);bitmap?.recycle();bitmap=page.bitmap
                        index=page.index;count=page.count
                    }.onFailure{
                        Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
                        if(count==0){dialog.dismiss();return@runOnUiThread}
                    }
                    status.text="${index+1} / $count";controls()
                }
            }
        }
        dialog.setOnDismissListener{
            closed=true;image.bind(null);bitmap?.recycle();bitmap=null
            if(!keep && !loading && !transferring)file.delete()
        }
        dialog.show()
        previous.setOnClickListener{go(index-1)}
        next.setOnClickListener{go(index+1)}
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener{shareCurrentPdf()}
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener{
            if(loading || transferring || count==0 || !allowed() || workRestricted())return@setOnClickListener
            val copy=SitePdfDestination.labels(language)
            fun saveOnDevice(){
                pendingPdf=file.name; pendingExportName=suggestedName
                try{
                    startActivityForResult(SiteLocalDocuments.restrict(this,SitePdfDestination.deviceIntent(suggestedName)),102)
                    keep=true;dialog.dismiss()
                }catch(e:Exception){pendingPdf=null;pendingExportName=null;Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
            fun saveInSharedFolder(){
                if(busy || !allowed() || pendingSharedPdfSave!=null)return
                if(!sharedWorkspaceAllowed()){
                    val message=if(internet.online)t(365) else SiteOfflineLabels.get(language).title
                    Toast.makeText(this,message,Toast.LENGTH_LONG).show()
                    return
                }
                val tree=workspaceFolder()
                val authorization=driveAuthorization()
                if(tree==null || authorization==null){
                    Toast.makeText(this,copy.notConnected,Toast.LENGTH_LONG).show();return
                }
                val save=SitePdfDestination.Pending(file.name,suggestedName,tree,authorization,sharedName)
                if(canWriteSharedPdfTree(Uri.parse(tree))){
                    keep=true;dialog.dismiss();writeSharedPdf(save)
                } else {
                    pendingSharedPdfSave=save
                    try{
                        startActivityForResult(SitePdfDestination.folderIntent(Uri.parse(tree)),SitePdfDestination.REQUEST)
                        Toast.makeText(this,copy.grant,Toast.LENGTH_LONG).show()
                        keep=true;dialog.dismiss()
                    }catch(e:Exception){
                        pendingSharedPdfSave=null
                        Toast.makeText(this,copy.failure,Toast.LENGTH_LONG).show()
                    }
                }
            }
            if(!sharedWorkspaceAllowed()){saveOnDevice();return@setOnClickListener}
            workDialog().setTitle(t(40)).setItems(arrayOf(copy.device,copy.shared)){_,which->
                if(!closed && !busy && !transferring && allowed()){
                    if(which==0)saveOnDevice() else saveInSharedFolder()
                }
            }.setNegativeButton(t(14),null).show()
        }
        controls();go(0)
    }
    private fun canWriteSharedPdfTree(tree:Uri):Boolean =
        checkUriPermission(tree,android.os.Process.myPid(),android.os.Process.myUid(),
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun sharedPdfSaveAccess(save:SitePdfDestination.Pending):Boolean =
        sharedWorkspaceAllowed() && driveAuthorization()==save.authorization && workspaceFolder()==save.tree

    private fun finishSharedPdfSave(resultCode:Int,data:Intent?){
        val save=pendingSharedPdfSave ?: return
        pendingSharedPdfSave=null
        if(resultCode!=RESULT_OK){reopenSharedPdfSave(save);return}
        if(!sharedPdfSaveAccess(save) || !SitePdfDestination.isExactWriteGrant(Uri.parse(save.tree),data) ||
            !canWriteSharedPdfTree(Uri.parse(save.tree))){
            Toast.makeText(this,SitePdfDestination.labels(language).failure,Toast.LENGTH_LONG).show()
            reopenSharedPdfSave(save)
            return
        }
        writeSharedPdf(save)
    }

    private fun reopenSharedPdfSave(save:SitePdfDestination.Pending){
        if(isDestroyed || isFinishing)return
        val file=save.cacheFile(cacheDir) ?: return
        if(save.sourceName==null)previewPdf(file,exportName=save.name)
        else if(sharedPdfSaveAccess(save))previewPdf(file,sharedName=save.sourceName,allowed={sharedPdfSaveAccess(save)})
        else file.delete()
    }

    private fun writeSharedPdf(save:SitePdfDestination.Pending){
        val file=save.cacheFile(cacheDir) ?: return
        val tree=Uri.parse(save.tree)
        fun authorized()=sharedPdfSaveAccess(save) && canWriteSharedPdfTree(tree)
        if(busy || !authorized()){
            Toast.makeText(this,SitePdfDestination.labels(language).failure,Toast.LENGTH_LONG).show()
            reopenSharedPdfSave(save);return
        }
        busy=true
        worker.execute{
            val result=runCatching {
                check(!WorkspaceAccess.providerOverlap(contentResolver,save.tree,prefs.getString("site_play_private_tree",null)))
                SafWorkspace(contentResolver,tree).savePdfInSharedRoot(file,save.name,::authorized)
            }
            if(result.isSuccess)file.delete()
            runOnUiThread{
                busy=false
                if(!isDestroyed && !isFinishing){
                    if(result.isSuccess)Toast.makeText(this,t(41),Toast.LENGTH_SHORT).show()
                    else {
                        Toast.makeText(this,SitePdfDestination.labels(language).failure,Toast.LENGTH_LONG).show()
                        reopenSharedPdfSave(save)
                    }
                }
            }
        }
    }

    private fun stockScreen(){
        body.addView(label(t(381),22f))
        body.addView(button(projects.find{it.id==stockProjectId}?.name ?: t(31)){
            workDialog().setTitle(t(1)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()){_,i->
                stockProjectId=projects.getOrNull(i-1)?.id;render()
            }.show()
        })
        body.addView(addEntryButton(t(384)){stockMoveDialog(null)})
        val today=LocalDate.now()
        val balances=StockRules.balances(purchases,purchaseDeliveries,stockMoves,today).filter{stockProjectId==null || it.key.projectId==stockProjectId}
        if(balances.isEmpty())body.addView(label(t(15)))
        for(v in balances){
            card(v.label,listOf(projects.find{it.id==v.key.projectId}?.name.orEmpty(),
                t(387)+": "+StockRules.display(v.quantity)+" "+v.unit).joinToString(" · ")){stockMoveDialog(v)}
        }
        body.addView(label(t(386),19f))
        val history=StockRules.movements(purchases,purchaseDeliveries,stockMoves)
            .filter{stockProjectId==null || it.key.projectId==stockProjectId}.sortedByDescending{it.date}
        for(v in history){
            val q=StockRules.display(v.amount)
            val detail=v.date+" · "+v.label+" · "+(if(v.amount.signum()>0)"+" else "")+q+" "+v.unit+
                " · "+projects.find{it.id==v.key.projectId}?.name.orEmpty()+
                " · "+t(if(v.sourceId.startsWith("delivery:"))27 else if(v.amount.signum()>0)385 else 383)
            if(v.sourceId.startsWith("manual:")){
                val id=v.sourceId.removePrefix("manual:")
                card(v.label,detail){
                    workDialog().setTitle(t(386)).setMessage(detail).setPositiveButton(t(14),null)
                        .setNeutralButton(t(34)){_,_->confirmRecordDeletion(DeleteRecord(detail){dao.deleteStockMovement(id)})}
                        .show()
                }
            }else body.addView(label(detail,14f))
        }
    }
    private fun stockMoveDialog(balance:StockRules.Balance?){
        if(projects.isEmpty()){Toast.makeText(this,t(16),Toast.LENGTH_LONG).show();return}
        val f=form()
        val p=spinner(f,1,projects.map{it.name+" · "+it.street},projects.indexOfFirst{it.id==(balance?.key?.projectId ?: stockProjectId)})
        val material=field(f,91,balance?.label.orEmpty());val unit=field(f,95,balance?.unit.orEmpty())
        val directions=listOf("in","out")
        val dir=spinner(f,65,listOf(t(385),t(383)),if(balance==null)0 else 1)
        if(balance!=null)listOf(p,material,unit).forEach{it.isEnabled=false}
        val qty=field(f,94,"");val date=dateField(f,12,LocalDate.now().toString());val notes=field(f,20,"",true)
        dialog(384,f){
            val q=EstimateMath.decimal(qty.text.toString())?.toPlainString()
            if(q==null)invalid() else{
                val v=StockMove(projectId=projects[p.selectedItemPosition].id,material=material.text.toString().trim(),
                    unit=unit.text.toString().trim(),direction=directions[dir.selectedItemPosition],quantity=q,date=date.text.toString().trim(),notes=notes.text.toString().trim())
                if(!StockRules.valid(v) || LocalDate.parse(v.date)>LocalDate.now())invalid()
                else if(!StockRules.canAppend(v,purchases,purchaseDeliveries,stockMoves)){
                    Toast.makeText(this,t(388),Toast.LENGTH_LONG).show();false
                }else{refresh{dao.saveStockMove(v)};true}
            }
        }
    }
    private fun checklistScreen(){
        body.addView(label(t(375),22f))
        body.addView(button(projects.find{it.id==checklistProjectId}?.name ?: t(31)){
            workDialog().setTitle(t(1)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()){_,i->
                checklistProjectId=projects.getOrNull(i-1)?.id;render()
            }.show()
        })
        body.addView(addEntryButton(t(379)){newChecklist()})
        body.addView(button(t(376)){checklistTemplateList()})
        val rows=checklistRuns.filter{checklistProjectId==null || it.projectId==checklistProjectId}
        if(rows.isEmpty())body.addView(label(t(15)))
        for(v in rows){
            card(v.title,listOf(v.date,projects.find{it.id==v.projectId}?.name.orEmpty(),
                t(69)+": "+v.checks.count{it=='1'}+"/"+v.checks.length).joinToString(" · "),editable=true){checklistRunDialog(v,true)}
            body.addView(pdfAction(){exportChecklist(v)})
        }
    }
    private fun checklistTemplateList(){
        val rows=checklistTemplates.toList()
        workDialog().setTitle(t(376)).setItems(rows.map{it.title}.toTypedArray()){_,i->checklistTemplateDialog(rows[i])}
            .setPositiveButton(t(377)){_,_->checklistTemplateDialog(null)}.setNegativeButton(t(14),null).show()
    }
    private fun checklistTemplateDialog(old:ChecklistTemplate?){
        val f=form();val title=field(f,7,old?.title.orEmpty())
        val items=field(f,378,old?.items.orEmpty(),true)
        dialog(377,f,remove=old?.let{v->DeleteRecord(v.title){dao.deleteChecklistTemplate(v.id)}}){
            val value=(old ?: ChecklistTemplate(title="",items="")).copy(title=title.text.toString().trim(),
                items=ChecklistRules.normalize(items.text.toString()),modifiedAt=Instant.now().toString())
            if(!ChecklistRules.valid(value))invalid() else{refresh{dao.saveChecklistTemplate(value,old!=null)};true}
        }
    }
    private fun newChecklist(){
        if(projects.isEmpty()){Toast.makeText(this,t(16),Toast.LENGTH_LONG).show();return}
        if(checklistTemplates.isEmpty()){checklistTemplateDialog(null);return}
        val f=form()
        val p=spinner(f,1,projects.map{it.name+" · "+it.street},projects.indexOfFirst{it.id==checklistProjectId})
        val template=spinner(f,376,checklistTemplates.map{it.title},0)
        val date=dateField(f,12,LocalDate.now().toString())
        dialog(379,f){
            val day=runCatching{LocalDate.parse(date.text.toString())}.getOrNull()
            if(day==null)invalid() else{
                val v=ChecklistRules.create(checklistTemplates[template.selectedItemPosition],projects[p.selectedItemPosition].id,day)
                checklistRunDialog(v,false);true
            }
        }
    }
    private fun checklistRunDialog(value:ChecklistRun,existing:Boolean){
        val f=form()
        f.addView(label(value.title,20f));f.addView(label(value.date+" · "+projects.find{it.id==value.projectId}?.name.orEmpty()))
        val boxes=ChecklistRules.items(value.items).mapIndexed{i,item->
            checkBox().apply{text=item;isChecked=value.checks.getOrNull(i)=='1';f.addView(this)}
        }
        val notes=field(f,20,value.notes,true)
        dialog(375,f,remove=if(existing)DeleteRecord(value.title+" · "+value.date){dao.deleteChecklistRun(value.id)} else null){
            val v=value.copy(checks=boxes.joinToString(""){if(it.isChecked)"1" else "0"},notes=notes.text.toString().trim(),modifiedAt=Instant.now().toString())
            if(!ChecklistRules.valid(v))invalid() else{refresh{dao.saveChecklistRun(v,existing)};true}
        }
    }
    private fun exportChecklist(v:ChecklistRun){
        withPdfLanguage{lang->
            val p=projects.find{it.id==v.projectId} ?: return@withPdfLanguage
            val c=clients.find{it.id==p.clientId}
            val file=File(cacheDir,"checklist-"+java.util.UUID.randomUUID()+".pdf")
            val exportName = SiteExportName.create(p.name, Labels.text(lang,375), SiteExportName.singleDay(listOf(v.date), LocalDate.now()))
            busy=true
            worker.execute{
                val result=runCatching{EstimatePdf.write(file,ChecklistRules.document(v,p,c,lang),profile=PdfProfile.read(prefs,lang))}
                runOnUiThread{
                    busy=false
                    if(isDestroyed || isFinishing){file.delete();return@runOnUiThread}
                    if(result.isSuccess)previewPdf(file,exportName=exportName) else{file.delete();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
                }
            }
        }
    }
    private fun timeScreen() {
        body.addView(label(t(42),22f))
        val person=workers.find { it.id==timeWorkerId }
        if(person==null){
            timeWorkerId=null
            shiftTimerPanel()
            body.addView(addEntryButton(t(327)) { workerDialog(null) })
            if(workers.isNotEmpty())body.addView(editEntryButton(t(43)) { workerList() })
        } else {
            body.addView(button("‹ "+t(43)){timeWorkerId=null;render()}.apply{tag="site-time-worker-list"})
            body.addView(label(person.name,22f).apply{setTypeface(null,Typeface.BOLD)})
        }
        body.addView(addEntryButton(t(329)) { shiftDialog(null) })
        body.addView(button(projects.find { it.id==timeProjectId }?.name ?: t(31)) {
            workDialog().setTitle(t(1)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()) { _,i ->
                timeProjectId=projects.getOrNull(i-1)?.id;timeAreaFilter=null;render()
            }.show()
        })
        body.addView(button(if(timeFrom==null && timeTo==null) t(52) else "${timeFrom ?: "…"} – ${timeTo ?: "…"}") { timePeriod() })
        areaFilter(timeProjectId,timeAreaFilter){timeAreaFilter=it}
        val shown=WorkTime.selected(shifts,timeProjectId,person?.id,timeFrom,timeTo)
            .filter{timeAreaFilter==null || shiftAreaIds[it.id]==timeAreaFilter}
        if(person==null){
            body.addView(label(t(43),19f).apply{setTypeface(null,Typeface.BOLD)})
            if(workers.isEmpty())body.addView(label(t(15)))
            for(worker in workers) {
                body.addView(button(worker.name){
                    if(!busy){timeWorkerId=worker.id;render()}
                }.apply{tag="site-time-worker-"+worker.id})
            }
            if(shown.isNotEmpty())timeReportActions(shown)
            return
        }
        body.addView(label(t(50)+": "+WorkTime.formatDuration(WorkTime.total(shown)),20f).apply{
            setTypeface(null,Typeface.BOLD);tag="site-time-worker-total"
        })
        if(shown.isEmpty()){
            body.addView(label(t(15)));return
        }
        timeReportActions(shown)
        val byDay=shown.groupBy{it.date}
        body.addView(label(t(62),18f).apply{setTypeface(null,Typeface.BOLD)})
        for((date,entries) in byDay.toSortedMap(reverseOrder())){
            body.addView(label(date+" · "+WorkTime.formatDuration(WorkTime.total(entries)),15f)
                .apply{tag="site-time-worker-day-"+date})
        }
        val assignments=shiftTaskTimes.groupBy{it.shiftId}
        shown.forEach { s ->
            val w=workers.find { it.id==s.workerId }?.name.orEmpty()
            val p=projects.find { it.id==s.projectId }?.name.orEmpty()
            val summary=listOf(p,projectAreas.firstOrNull{it.id==shiftAreaIds[s.id]}?.name.orEmpty(),WorkTime.formatTime(s.startMinute)+" – "+WorkTime.formatTime(s.endMinute)+(if(s.overnight) " (+1)" else ""),t(48)+": "+s.breakMinutes,t(50)+": "+WorkTime.formatDuration(requireNotNull(WorkTime.minutes(s)).toLong()),s.notes).filter{it.isNotBlank()}.joinToString("\n")
            val portions=assignments[s.id].orEmpty()
            card(s.date+" · "+w,summary,editable=true) {
                shiftDialog(s,crewPortions=portions)
            }.tag="site-time-shift-"+s.id
        }
    }
    private fun reportShiftAreas():Map<String,ProjectArea> {
        val byId=projectAreas.associateBy{it.id}
        return shiftAreaIds.mapNotNull{(shift,area)->byId[area]?.let{shift to it}}.toMap()
    }

    private fun timeReportActions(shown:List<WorkShift>){
        body.addView(pdfAction(enabled=true) { exportTime(shown,false) })
        body.addView(button(CrewTimerLabels.get(language).exportExcel) { exportTime(shown,true) }.apply{tag="site-time-export-excel"})
        body.addView(button(t(62)) { timeSummaryDialog(shown) })
    }
    private fun timeSummaryDialog(records:List<WorkShift>){
        val report=TimeReport.create(records,workers,projects,language,timeFrom,timeTo,taskTimes=shiftTaskTimes,shiftAreas=reportShiftAreas())
        val f=form()
        f.addView(label(report.period))
        for(total in report.summaries)f.addView(label(total.label+": "+WorkTime.formatDuration(total.minutes)))
        workDialog().setTitle(t(62)).setView(ScrollView(this).apply{addView(f)}).setPositiveButton(t(14),null).show()
    }

    private fun exportProjectName(ids: List<String>, language: String): String? {
        val unique=ids.toSet()
        return if(unique.size>1) Labels.text(language,31) else projects.find { it.id==unique.singleOrNull() }?.name
    }

    private fun exportTime(records: List<WorkShift>, xlsx: Boolean) {
        if(xlsx)chooseSpreadsheetLanguage{chosen->exportTime(records,true,chosen)}
        else withPdfLanguage{chosen->exportTime(records,false,chosen)}
    }
    private fun exportTime(records: List<WorkShift>, xlsx: Boolean,documentLanguage:String) {
        val snapshot=TimeReport.create(records,workers,projects,documentLanguage,timeFrom,timeTo,taskTimes=shiftTaskTimes,shiftAreas=reportShiftAreas())
        val projectName = exportProjectName(records.map { it.projectId }, documentLanguage)
        val date = SiteExportName.singleDay(records.map { it.date }, LocalDate.now())
        val exportName = SiteExportName.create(projectName, Labels.text(documentLanguage,42), date, if(xlsx) "xlsx" else "pdf")
        val file=File(cacheDir,"time-"+java.util.UUID.randomUUID()+if(xlsx) ".xlsx" else ".pdf")
        busy=true
        worker.execute {
            val result=runCatching {
                if(xlsx) TimeXlsx.write(file,snapshot) else TimePdf.write(file,snapshot,PdfProfile.read(prefs,documentLanguage))
            }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing) { file.delete(); return@runOnUiThread }
                if(result.isSuccess){
                    if(xlsx)reopenExport(file,exportName)
                    else previewPdf(file,exportName=exportName)
                } else { file.delete(); Toast.makeText(this,t(18),Toast.LENGTH_LONG).show() }
            }
        }
    }
    private fun reopenExport(file: File, exportName: String? = null) {
        if(workRestricted()){file.delete();showOrHideOfflineGate();return}
        if(file.extension=="pdf") {
            if(file.name.startsWith("drive-preview-")) {
                file.delete()
            } else previewPdf(file,exportName=exportName)
            return
        }
        val zip=file.extension=="zip"
        val encrypted=file.extension=="tsbackup"
        val key=if(zip)233 else if(encrypted)13 else 60
        var keep=false
        val localBackup=SitePrivateBackupAccess.isBackupExport(file.name)
        if(localBackup && !hasLocalBackupPremium()){file.delete();return}
        val dialog=workDialog().setTitle(t(key)).setMessage(if(localBackup)t(265) else exportName ?: file.name)
            .setNegativeButton(t(14),null).setPositiveButton(t(key)) { _,_ ->
                if(workRestricted() || localBackup && !hasLocalBackupPremium())return@setPositiveButton
                pendingPdf=file.name;pendingExportName=exportName
                try {
                    val intent=Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        type=if(zip)"application/zip" else if(encrypted)"application/octet-stream" else "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        addCategory(Intent.CATEGORY_OPENABLE)
                        if(localBackup)putExtra(Intent.EXTRA_LOCAL_ONLY,true)
                        val filename=if(localBackup){
                            val timestamp=java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd_HH-mm-ss",java.util.Locale.ROOT))
                            "Tarkastus_Site_backup_$timestamp."+file.extension
                        }else exportName ?: "Tarkastus_" + LocalDate.now() + "." + file.extension
                        putExtra(Intent.EXTRA_TITLE,filename)
                    }
                    startActivityForResult(if(sharedWorkspaceAllowed() && !localBackup)intent else SiteLocalDocuments.restrict(this,intent),102)
                    keep=true
                } catch(e:Exception) { pendingPdf=null; pendingExportName=null; Toast.makeText(this,t(18),Toast.LENGTH_LONG).show() }
            }.create()
        dialog.setOnDismissListener { if(!keep) file.delete() }
        dialog.show()
    }
    private fun workerList() {
        val records=workers.toList()
        editableDirectory(43,327,records.map{listOf(it.name,it.employer).filter(String::isNotBlank).joinToString(" · ")},
            {workerDialog(null)},{i->workerDialog(records[i])})
    }
    private fun workerDialog(old: Worker?) {
        val f=form(); val name=field(f,330,old?.name.orEmpty()); val employer=field(f,53,old?.employer.orEmpty())
        dialog(if(old==null)327 else 44,f,remove=old?.let{v->DeleteRecord(v.name){if(noTimerLink(v.id,false))dao.deleteWorker(v.id) else 0}}) {
            val n=name.text.toString().trim(); val e=employer.text.toString().trim()
            if(n.isBlank()) invalid() else {
                val value=(old ?: Worker(name=n)).copy(name=n,employer=e,modifiedAt=Instant.now().toString())
                refresh { if(old==null) dao.insertWorker(value) else check(dao.updateWorker(value)==1) }; true
            }
        }
    }
    private fun shiftTimerPanel(){
        fun l(k:Int)=TimerLabels.text(language,k)
        val state=runCatching{ShiftTimerStore.read(this)}.getOrElse{
            body.addView(label(t(18)));return
        }
        // If a process died after committing the shift, its stable ID prevents a second save.
        if(state!=null && shifts.any{it.id==state.id}){
            runCatching{ShiftTimerStore.clear(this,state.id)}.onFailure{body.addView(label(t(18)))}
            if(runCatching{ShiftTimerStore.read(this)}.getOrNull()!=null)return
            crewTimerPanel(timeProjectId);return
        }
        if(state==null){crewTimerPanel(timeProjectId);return}
        val panel=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;background=background(Color.WHITE);setPadding(dp(10),dp(8),dp(10),dp(8))
        }
        panel.addView(label(l(0),20f))
        panel.addView(label(listOf(workers.find{it.id==state.workerId}?.name.orEmpty(),projects.find{it.id==state.projectId}?.name.orEmpty()).joinToString(" · ")))
        timerState=state;timerText=label("—",22f).also{panel.addView(it)}
        timerTick.run()
        fun change(pause:Boolean,stop:Boolean=false){
            if(busy)return
            if(runCatching{ShiftTimerStore.save(this,state.transition(ShiftTimerStore.clock(this),pause,stop),state)}.isSuccess){
                if(ShiftTimerStore.read(this)?.autoStopped==true)refresh() else render()
            }
            else Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
        }
        if(!state.stopped){
            panel.addView(button(l(if(state.paused)3 else 2)){change(!state.paused)})
            panel.addView(button(l(4)){change(state.paused,true)})
        }else{
            val proposal=state.proposal()
            if(proposal!=null)panel.addView(button(l(5)){shiftDialog(null,proposal)})
            else panel.addView(label(l(6),14f))
        }
        panel.addView(button(t(34)){
            workDialog().setTitle(t(34)).setMessage(l(0)).setNegativeButton(t(14),null)
                .setPositiveButton(t(34)){_,_->
                    if(runCatching{ShiftTimerStore.clear(this,state.id)}.isSuccess)render()
                    else Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
                }.show()
        })
        body.addView(panel)
    }
    private fun currentCrewTimers():List<CrewMember>? {
        val state=runCatching{CrewTimerStore.read(this)}.getOrElse{
            body.addView(label(t(18)));return null
        }
        val savedIds=shifts.mapTo(hashSetOf()){it.id}
        val unsaved=state.members.filterNot{it.timer.id in savedIds}
        val cleaned=state.members.filter{it.timer.stopped && it.timer.id in savedIds}
            .fold(state){value,row->value.clearSaved(row.timer.workerId,row.timer.id)}
        if(cleaned!=state)runCatching{CrewTimerStore.save(this,cleaned,state)}
        return unsaved
    }

    private fun homeCrewTimer(projectId:String?) {
        if(runCatching{ShiftTimerStore.read(this)!=null}.getOrDefault(true)){
            body.addView(button(TimerLabels.text(language,0)){navigate(4,true)});return
        }
        val members=currentCrewTimers() ?: return
        val title=CrewTimerLabels.get(language).title
        if(members.isEmpty()){
            body.addView(button(title+" · "+TimerLabels.text(language,1)){startCrewTimers(projectId,true)}
                .apply{tag="site-crew-start"})
        }else{
            val summary=CrewTimerLabels.status(language,members)
            body.addView(button("$title · $summary ›"){navigate(SiteNavigation.CREW_TIMERS)}
                .apply{tag="site-crew-summary";contentDescription="$title · $summary"})
        }
    }

    private fun crewTimerPanel(startProjectId:String?,startFromHome:Boolean=false){
        val copy=CrewTimerLabels.get(language)
        val visible=currentCrewTimers() ?: return
        body.addView(button(copy.title+" · "+TimerLabels.text(language,1)){startCrewTimers(startProjectId,startFromHome)}.apply{
            tag="site-crew-start"
        })
        if(visible.isEmpty())return
        val live=visible.filterNot{it.timer.stopped}
        if(live.isNotEmpty()){
            // Prefer the active crew's project; keep its area/task only when the work context is unambiguous.
            val cohort=live.filter{it.timer.projectId==startProjectId}.ifEmpty{live}
            val sharedProject=cohort.map{it.timer.projectId}.distinct().singleOrNull()
            val sharedArea=cohort.map{it.timer.areaId}.distinct().singleOrNull()
            val sharedTask=cohort.map{it.task?.id}.distinct().singleOrNull()
            body.addView(actionButton(t(327),SiteSuiteStyle.Action.PRIMARY){
                startCrewTimers(sharedProject ?: startProjectId,startFromHome,
                    enterName=true,crewAreaId=sharedArea,crewTaskId=sharedTask,
                    crewProjectIds=cohort.mapTo(hashSetOf()){it.timer.projectId})
            }.apply{tag="site-crew-add-worker"})
        }
        if(live.size>1)body.addView(button(copy.stopAll){
            if(busy || interceptOfflineWork())return@button
            workDialog().setTitle(copy.stopAll+"?")
                .setMessage(CrewTimerLabels.status(language,live))
                .setNegativeButton(t(14),null)
                .setPositiveButton(copy.stopAll){_,_->stopCrewTimers(live.map{it.timer.workerId}.toSet())}.show()
        }.apply{tag="site-crew-stop-all"})
        val names=workers.associateBy{it.id}
        val sites=projects.associateBy{it.id}
        fun timerLabel(k:Int)=TimerLabels.text(language,k)
        for(member in visible){
            val timer=member.timer
            val panel=LinearLayout(this).apply{
                orientation=LinearLayout.VERTICAL
                SiteSuiteStyle.tile(this)
                setPadding(dp(10),dp(8),dp(10),dp(8))
            }
            panel.addView(label(listOfNotNull(names[timer.workerId]?.name,sites[timer.projectId]?.name,projectAreas.firstOrNull{it.id==timer.areaId}?.name)
                .joinToString(" · "),18f))
            panel.addView(label(member.task?.title ?: t(71),14f))
            panel.addView(label("—",16f).also{crewTimerViews.add(it to timer)})
            if(!timer.stopped){
                panel.addView(button(timerLabel(if(timer.paused)3 else 2)){
                    changeCrewState{current,clock->
                        if(timer.paused)current.resume(timer.workerId,clock) else current.pause(timer.workerId,clock)
                    }
                }.apply{tag="site-crew-pause-"+timer.workerId})
                panel.addView(button(copy.changeTask){chooseCrewTask(timer)}.apply{tag="site-crew-task-"+timer.workerId})
                panel.addView(button(timerLabel(4)){stopCrewTimers(setOf(timer.workerId))}.apply{
                    contentDescription=timerLabel(4)+" · "+names[timer.workerId]?.name.orEmpty()
                    tag="site-crew-stop-"+timer.workerId
                })
            }else{
                val proposal=member.proposal()
                val draftCopy=CrewDraftLabels.get(language)
                panel.addView(label(draftCopy.pending,14f).apply{tag="site-crew-pending-"+timer.workerId})
                if(proposal!=null){
                    if(shifts.any{it.id!=timer.id && it.workerId==timer.workerId && WorkTime.overlaps(it,proposal.shift)})
                        panel.addView(label(t(55),14f).apply{tag="site-crew-overlap-"+timer.workerId})
                    panel.addView(actionButton(timerLabel(5),SiteSuiteStyle.Action.PRIMARY){
                        shiftDialog(null,crewPortions=crewShiftAllocations(proposal),crewDraft=member)
                    }.apply{tag="site-crew-review-"+timer.workerId})
                } else panel.addView(label(timerLabel(6),14f))
                panel.addView(actionButton(draftCopy.discard,SiteSuiteStyle.Action.SECONDARY){
                    workDialog().setTitle(draftCopy.discard)
                        .setMessage(draftCopy.pending+"\n\n"+names[timer.workerId]?.name.orEmpty())
                        .setNegativeButton(t(14),null).setPositiveButton(draftCopy.discard){_,_->
                            changeCrewState{current,_->current.clearSaved(timer.workerId,timer.id)}
                        }.show()
                }.apply{tag="site-crew-discard-draft-"+timer.workerId})
            }
            body.addView(panel,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})
        }
        timerHandler.removeCallbacks(crewTimerTick)
        crewTimerTick.run()
    }

    private fun startCrewTimers(projectId:String?,fromHome:Boolean,enterName:Boolean=false,
                                crewAreaId:String?=null,crewTaskId:String?=null,
                                crewProjectIds:Set<String> = emptySet()){
        if(busy || interceptOfflineWork())return
        if(projects.isEmpty()){Toast.makeText(this,t(16),Toast.LENGTH_LONG).show();return}
        val initial=runCatching{
            check(ShiftTimerStore.read(this)==null)
            CrewTimerStore.read(this)
        }.getOrElse{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return}
        val unavailable=initial.members.mapTo(hashSetOf()){it.timer.workerId}
        val choices=workers.filterNot{it.id in unavailable}
        val f=form()
        f.addView(label(CrewTimerLabels.get(language).title,18f))
        val staged=linkedMapOf<String,Worker>()
        val selected=workerPicker(f,43,if(fromHome || enterName)emptySet() else setOfNotNull(timeWorkerId),eligible=choices)
        fun enterWorkerName(){
            val entry=form()
            val name=field(entry,330).apply{
                filters=arrayOf(android.text.InputFilter.LengthFilter(160))
                contentDescription=t(330)
            }
            val employer=field(entry,53).apply{filters=arrayOf(android.text.InputFilter.LengthFilter(160))}
            dialog(327,entry){
                val displayName=CrewWorkerEntry.clean(name.text.toString())
                val company=CrewWorkerEntry.clean(employer.text.toString())
                if(displayName.isBlank())invalid()
                else {
                    val matches=CrewWorkerEntry.matches(workers+staged.values,displayName,company)
                    val person=matches.singleOrNull()
                    if(matches.size>1 || (person!=null && person.id in unavailable))invalid()
                    else {
                        selected.addAndSelect(person ?: Worker(name=displayName,employer=company).also{staged[it.id]=it})
                        true
                    }
                }
            }
        }
        f.addView(button(t(327),::enterWorkerName))
        val sites=projects.filter{!enterName || it.id in crewProjectIds}
        if(sites.isEmpty()){invalid();return}
        val p=spinner(f,1,sites.map{it.name+" · "+it.street},sites.indexOfFirst{it.id==projectId})
        var chosen=tasks.firstOrNull{
            it.id==crewTaskId && it.projectId==projectId &&
                (taskAreaIds[it.id]==null || taskAreaIds[it.id]==crewAreaId)
        }
        val taskView=label(chosen?.title ?: t(71),14f)
        val area=areaPicker(f,p,sites,if(enterName)crewAreaId else if(fromHome)null else timeAreaFilter,
            projectChanged={
                if(chosen?.projectId!=sites.getOrNull(p.selectedItemPosition)?.id){chosen=null;taskView.text=t(71)}
            },areaChanged={selectedArea->
                if(chosen?.let{taskAreaIds[it.id]}?.let{it!=selectedArea}==true){chosen=null;taskView.text=t(71)}
            })
        f.addView(button(CrewTimerLabels.get(language).changeTask){
            val taskList=tasks.filter{it.projectId==sites.getOrNull(p.selectedItemPosition)?.id &&
                (area()==null || taskAreaIds[it.id]==null || taskAreaIds[it.id]==area())}
            workDialog().setTitle(CrewTimerLabels.get(language).changeTask)
                .setItems((listOf(t(71))+taskList.map{it.title}).toTypedArray()){_,position->
                    chosen=taskList.getOrNull(position-1);taskView.text=chosen?.title ?: t(71)
                }.setNegativeButton(t(14),null).show()
        })
        f.addView(taskView)
        dialog(45,f,saveCaption=TimerLabels.text(language,1)) {
            val people=selected();val project=sites.getOrNull(p.selectedItemPosition)?.id
            if(project==null || people.isEmpty())invalid()
            else {
                val task=chosen?.takeIf{it.projectId==project}?.let{CrewTask(it.id,it.title)}
                val areaId=area()
                val newWorkers=people.mapNotNull(staged::get)
                if(newWorkers.isEmpty()){
                    changeCrewState{current,clock->
                        check(ShiftTimerStore.read(this)==null)
                        current.start(people,project,task,clock,java.time.ZoneId.systemDefault(),areaId)
                    }
                }else if(interceptOfflineWork()) false else {
                    refresh {
                        check(ShiftTimerStore.read(this)==null)
                        val current=CrewTimerStore.read(this)
                        val next=current.start(people,project,task,ShiftTimerStore.clock(this),java.time.ZoneId.systemDefault(),areaId)
                        // Commit the directory entries first so no running timer can reference a missing worker.
                        SiteDatabase.get(this).runInTransaction(Runnable {
                            val registered=dao.workers().associateBy{it.id}.toMutableMap()
                            for(person in newWorkers){
                                val existing=registered[person.id]
                                if(existing==null){
                                    check(CrewWorkerEntry.matches(registered.values,person.name,person.employer).isEmpty())
                                    dao.insertWorker(person)
                                    registered[person.id]=person
                                }else check(existing==person)
                            }
                            check(people.all(registered::containsKey))
                        })
                        CrewTimerStore.save(this,next,current)
                    }
                    true
                }
            }
        }
        if(enterName)enterWorkerName()
    }

    private fun chooseCrewTask(timer:ShiftTimer){
        if(busy || interceptOfflineWork())return
        val list=tasks.filter{it.projectId==timer.projectId && (timer.areaId==null || taskAreaIds[it.id]==null || taskAreaIds[it.id]==timer.areaId)}
        val title=CrewTimerLabels.get(language).changeTask
        workDialog().setTitle(title).setItems((listOf(t(71))+list.map{it.title}).toTypedArray()){_,i->
            val selected=list.getOrNull(i-1)?.let{CrewTask(it.id,it.title)}
            changeCrewState{current,clock->current.switchTask(timer.workerId,selected,clock)}
        }.setNegativeButton(t(14),null).show()
    }

    private fun changeCrewState(renderAfter:Boolean=true,transition:(CrewTimer,ShiftTimer.Clock)->CrewTimer):Boolean {
        if(busy || interceptOfflineWork())return false
        val changed=runCatching{
            val store=CrewTimerStore.read(this)
            CrewTimerStore.save(this,transition(store,ShiftTimerStore.clock(this)),store)
        }
        if(changed.isFailure){Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return false}
        if(renderAfter)render()
        return true
    }

    private fun stopCrewTimers(workerIds:Set<String>){
        val stopped=changeCrewState(renderAfter=false){current,clock->
            current.members.asSequence().filter{it.timer.workerId in workerIds && !it.timer.stopped}
                .fold(current){next,member->next.stop(member.timer.workerId,clock)}
        }
        if(stopped)saveStoppedCrewTimers(workerIds)
    }

    private fun saveStoppedCrewTimers(workerIds:Set<String>){
        if(busy)return
        // Saving already-stopped work is the second half of Stop, even if Free loses network now.
        refresh{
            val state=CrewTimerStore.read(this)
            for(member in state.members.filter{it.timer.workerId in workerIds && it.timer.stopped}){
                val timer=member.timer
                runCatching{
                    if(dao.shiftById(timer.id)==null){
                        val proposal=member.proposal() ?: return@runCatching
                        dao.saveCrewShiftInArea(proposal.shift,crewShiftAllocations(proposal),timer.areaId?.takeIf{dao.projectArea(it)?.projectId==timer.projectId})
                    }
                    clearCommittedCrewDraft(timer)
                }.onFailure{
                    // Other workers may already be committed. Always reload the real database
                    // snapshot and leave this stopped draft available for review.
                    android.util.Log.w("SiteCrewTimer","Stopped shift pending: "+it.javaClass.simpleName)
                }
            }
        }
    }

    private fun clearCommittedCrewDraft(timer:ShiftTimer){
        runCatching{
            val current=CrewTimerStore.read(this)
            CrewTimerStore.save(this,current.clearSaved(timer.workerId,timer.id),current)
        }.onFailure{android.util.Log.w("SiteCrewTimer","Saved shift draft cleanup deferred")}
    }

    private fun shiftDialog(old:WorkShift?,draft:WorkShift?=null,newProjectId:String?=timeProjectId,
                            newDate:LocalDate=LocalDate.now(),initialWorkerIds:Set<String> = setOfNotNull(timeWorkerId),
                            crewPortions:List<ShiftTaskTime> = emptyList(),crewDraft:CrewMember?=null) {
        if(projects.isEmpty()) { Toast.makeText(this,t(16),Toast.LENGTH_LONG).show(); return }
        val f=form()
        val crewDraftShift=crewDraft?.proposal()?.shift
        if(crewDraft!=null && (crewDraftShift==null || crewPortions.isEmpty())){invalid();return}
        val unsaved=draft ?: crewDraftShift
        val initial=old ?: unsaved
        if(unsaved!=null && (workers.none{it.id==unsaved.workerId} || projects.none{it.id==unsaved.projectId})){invalid();return}
        val manualBatch=initial==null
        val shiftWorkers=workers.toList()
        var updateTotal:()->Unit={}
        val selected=if(manualBatch)workerPicker(f,43,initialWorkerIds){updateTotal()} else null
        val stagedWorkers=linkedMapOf<String,Worker>()
        if(selected!=null)f.addView(addEntryButton(t(327)){
            val entry=form()
            val name=field(entry,330).apply{
                filters=arrayOf(android.text.InputFilter.LengthFilter(160))
                contentDescription=t(330)
            }
            val employer=field(entry,53).apply{filters=arrayOf(android.text.InputFilter.LengthFilter(160))}
            dialog(327,entry){
                val displayName=CrewWorkerEntry.clean(name.text.toString())
                val company=CrewWorkerEntry.clean(employer.text.toString())
                val matches=CrewWorkerEntry.matches(shiftWorkers+stagedWorkers.values,displayName,company)
                if(displayName.isBlank() || matches.size>1)invalid()
                else{
                    selected.addAndSelect(matches.singleOrNull()
                        ?: Worker(name=displayName,employer=company).also{stagedWorkers[it.id]=it})
                    true
                }
            }
        })
        val w=if(manualBatch)null else spinner(f,43,shiftWorkers.map{it.name+" · "+it.employer},
            shiftWorkers.indexOfFirst{it.id==initial?.workerId})
        val p=spinner(f,1,projects.map{it.name+" · "+it.street},projects.indexOfFirst{it.id==(initial?.projectId ?: newProjectId)})
        val crewEdit=(old!=null || crewDraft!=null) && crewPortions.isNotEmpty()
        if(crewEdit){w?.isEnabled=false;p.isEnabled=false}
        val area:()->String? = if(crewDraft==null){
            areaPicker(f,p,projects.toList(),if(old!=null)shiftAreaIds[old.id] else timeAreaFilter)
        } else {
            val copy=ProjectAreaLabels.get(language)
            val capturedArea=crewDraft.timer.areaId
            f.addView(label(copy.area+": "+(projectAreas.firstOrNull{it.id==capturedArea}?.name ?: copy.wholeProject)))
            val keptArea:()->String? = {capturedArea}
            keptArea
        }
        val date=dateField(f,12,initial?.date ?: newDate.toString())
        val start=field(f,46,WorkTime.formatTime(initial?.startMinute ?: 420)).apply{
            if(crewDraft!=null)contentDescription=t(46)
        }
        val end=field(f,47,WorkTime.formatTime(initial?.endMinute ?: 930)).apply{
            if(crewDraft!=null)contentDescription=t(47)
        }
        fun picker(input: EditText) {
            input.setOnClickListener {
                val m=WorkTime.parseTime(input.text.toString()) ?: 0
                android.app.TimePickerDialog(this,{_,h,minute -> input.setText(WorkTime.formatTime(h*60+minute))},m/60,m%60,true).show()
            }
        }
        picker(start); picker(end)
        val overnight=checkBox().apply { text=t(49); isChecked=initial?.overnight ?: false; f.addView(this) }
        val pause=field(f,48,(initial?.breakMinutes ?: 30).toString()).apply { inputType=android.text.InputType.TYPE_CLASS_NUMBER }
        val notes=field(f,20,initial?.notes.orEmpty(),true)
        val total=label(t(50)+": —",18f); f.addView(total)
        crewPortions.singleOrNull()?.let{f.addView(label(t(63)+": "+it.taskTitle.ifBlank{t(71)}))}
        val splitTotal=if(crewPortions.size>1)label("",16f).also{f.addView(it)} else null
        val portions=if(crewPortions.size>1)crewPortions.map{portion->
            field(f,portion.taskTitle.ifBlank{t(71)}+" · "+t(50),WorkTime.formatDuration(portion.minutes.toLong()))
        } else emptyList()
        fun candidate(workerId:String): WorkShift? {
            val a=WorkTime.parseTime(start.text.toString()) ?: return null
            val b=WorkTime.parseTime(end.text.toString()) ?: return null
            val c=pause.text.toString().toIntOrNull() ?: return null
            val d=date.text.toString().trim()
            val project=projects.getOrNull(p.selectedItemPosition)?.id ?: return null
            return (initial ?: WorkShift(workerId=workerId,projectId=project,date=d,startMinute=a,endMinute=b,overnight=overnight.isChecked,breakMinutes=c))
                .copy(workerId=workerId,projectId=project,date=d,startMinute=a,endMinute=b,overnight=overnight.isChecked,breakMinutes=c,notes=notes.text.toString().trim(),modifiedAt=Instant.now().toString())
        }
        fun ids()=selected?.invoke() ?: listOfNotNull(w?.selectedItemPosition?.let{shiftWorkers.getOrNull(it)?.id})
        fun portionMinutes()=portions.map{WorkTime.parseDuration(it.text.toString().trim())}
        fun update() {
            val minutes=ids().firstOrNull()?.let(::candidate)?.let(WorkTime::minutes)
            fun shown(value:Int?)=value?.let{WorkTime.formatDuration(it.toLong())} ?: "—"
            total.text=t(50)+": "+shown(minutes)
            val split=portionMinutes()
            if(splitTotal!=null)splitTotal.text=t(63)+": "+shown(split.takeIf{it.all{value->value!=null}}?.sumOf{it ?: 0})+" / "+shown(minutes)
        }
        updateTotal=::update
        val listener=object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?,start: Int,count: Int,after: Int) {}
            override fun onTextChanged(s: CharSequence?,start: Int,before: Int,count: Int) { update() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        }
        (listOf(date,start,end,pause)+portions).forEach { it.addTextChangedListener(listener) }
        overnight.setOnCheckedChangeListener { _,_ -> update() }
        total.post{update()}
        dialog(45,f,remove=old?.let{v->DeleteRecord(v.date+" · "+workers.find{it.id==v.workerId}?.name.orEmpty()){dao.deleteShift(v.id)}}) {
            val chosen=ids()
            val values=chosen.mapNotNull(::candidate)
            val corrected=if(crewEdit)values.singleOrNull()?.let{value->
                ShiftTaskAllocationRules.corrected(value,crewPortions,portionMinutes())
            } else null
            if(chosen.isEmpty() || values.size!=chosen.size || values.any{WorkTime.minutes(it)==null} || (crewEdit && corrected==null))invalid()
            else if(values.any{v->shifts.any{it.id!=v.id && it.workerId==v.workerId && WorkTime.overlaps(it,v)}}) {
                Toast.makeText(this,t(55),Toast.LENGTH_LONG).show();false
            } else {
                val areaId=area()
                refresh{
                    if(crewDraft!=null){
                        check(CrewTimerStore.read(this).members.any{it==crewDraft})
                        check(dao.shiftById(crewDraft.timer.id)==null)
                        dao.saveCrewShiftInArea(values.single(),requireNotNull(corrected),areaId)
                        clearCommittedCrewDraft(crewDraft.timer)
                    } else if(manualBatch)dao.saveNewShiftsWithWorkers(values,chosen.mapNotNull(stagedWorkers::get),areaId)
                    else {
                        if(draft!=null){
                            check(ShiftTimerStore.read(this)?.let{it.id==draft.id && it.stopped}==true)
                            check(dao.shifts().none{it.id==draft.id})
                        }
                        if(crewEdit)dao.correctCrewShiftInArea(requireNotNull(old),values.single(),crewPortions,requireNotNull(corrected),areaId)
                        else dao.saveManualShiftsInArea(values,old!=null,false,areaId)
                        if(draft!=null)runCatching{ShiftTimerStore.clear(this,draft.id)}.onFailure{android.util.Log.w("ShiftTimer","Saved draft cleanup failed")}
                    }
                };true
            }
        }
    }
    private fun timePeriod() {
        val f=form(); val today=LocalDate.now()
        val from=dateField(f,38,timeFrom?.toString() ?: today.withDayOfMonth(1).toString(),optional=true)
        val to=dateField(f,39,timeTo?.toString() ?: today.toString(),optional=true)
        val options=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        fun range(a: LocalDate?,b: LocalDate?) { from.setText(a?.toString().orEmpty()); to.setText(b?.toString().orEmpty()) }
        options.addView(button(t(56)) { range(today,today) })
        options.addView(button(t(57)) { val monday=today.with(java.time.DayOfWeek.MONDAY); range(monday,monday.plusDays(6)) })
        options.addView(button(t(58)) { range(today.withDayOfMonth(1),today.withDayOfMonth(today.lengthOfMonth())) })
        options.addView(button(t(52)) { range(null,null) })
        f.addView(options)
        dialog(59,f) {
            val a=from.text.toString().trim(); val b=to.text.toString().trim()
            val start=runCatching { if(a.isBlank()) null else LocalDate.parse(a) }
            val end=runCatching { if(b.isBlank()) null else LocalDate.parse(b) }
            if(start.isFailure || end.isFailure || (start.getOrNull()!=null && end.getOrNull()!=null && start.getOrNull()!!.isAfter(end.getOrNull()!!))) invalid()
            else { timeFrom=start.getOrNull(); timeTo=end.getOrNull(); render(); true }
        }
    }
    private fun taskScreen() {
        body.addView(label(t(63),22f))
        body.addView(addEntryButton(t(64)) { taskDialog(null) })
        body.addView(button(projects.find { it.id==taskProjectId }?.name ?: t(31)) {
            workDialog().setTitle(t(1)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()) { _,i ->
                taskProjectId=projects.getOrNull(i-1)?.id;taskAreaFilter=null;render()
            }.show()
        })
        body.addView(button(taskStatus?.let { statusLabel(it) } ?: t(70)) {
            workDialog().setTitle(t(65)).setItems((listOf(t(70))+TaskRules.statuses.map(::statusLabel)).toTypedArray()) { _,i ->
                taskStatus=TaskRules.statuses.getOrNull(i-1); render()
            }.show()
        })
        areaFilter(taskProjectId,taskAreaFilter){taskAreaFilter=it}
        val shown=TaskRules.selected(tasks,taskProjectId,taskStatus)
            .filter{taskAreaFilter==null || taskAreaIds[it.id]==taskAreaFilter}
        val today=LocalDate.now()
        body.addView(pdfAction(enabled=shown.isNotEmpty()) { exportTasks(shown) })
        if(shown.isNotEmpty()) body.addView(button(t(82)) { showGantt(shown) })
        body.addView(label(t(69)+": "+shown.count{it.status=="done"}+" / "+shown.size+" · "+t(74)+": "+shown.count{TaskRules.overdue(it,today)}))
        if(shown.isEmpty()) body.addView(label(t(15)))
        shown.forEach { value ->
            val summary=listOf(projects.find{it.id==value.projectId}?.name.orEmpty(),
                projectAreas.firstOrNull{it.id==taskAreaIds[value.id]}?.name.orEmpty(),
                workers.filter{it.id in assignmentIds(value.workerId,taskWorkerIds[value.id].orEmpty())}
                    .joinToString(", "){it.name}.ifBlank{t(71)},
                value.startDate+" – "+value.endDate,statusLabel(value.status)+" · "+value.progress+"%",
                if(TaskRules.overdue(value,today)) t(74) else "",
                if(TaskRules.scheduleConflict(value,tasks,taskDependencies)) t(84) else "",value.notes).filter{it.isNotBlank()}.joinToString("\n")
            card(value.title,summary,editable=true) { taskDialog(value) }
        }
    }
    private fun statusLabel(status:String):String=t(66+TaskRules.statuses.indexOf(status).coerceAtLeast(0))
    private fun taskDialog(old: SiteTask?) {
        if(projects.isEmpty()) { Toast.makeText(this,t(16),Toast.LENGTH_LONG).show(); return }
        val f=form()
        val p=spinner(f,1,projects.map{it.name+" · "+it.street},projects.indexOfFirst{it.id==(old?.projectId ?: taskProjectId)})
        val area=areaPicker(f,p,projects.toList(),if(old==null)taskAreaFilter else taskAreaIds[old.id])
        val title=field(f,7,old?.title.orEmpty())
        val assigned=workerPicker(f,30,assignmentIds(old?.workerId,taskWorkerIds[old?.id].orEmpty()))
        val start=dateField(f,72,old?.startDate ?: LocalDate.now().toString())
        val end=dateField(f,73,old?.endDate ?: LocalDate.now().toString())
        val state=spinner(f,65,TaskRules.statuses.map(::statusLabel),TaskRules.statuses.indexOf(old?.status ?: "planned"))
        val resources=field(f,75,old?.resources.orEmpty(),true)
        val materials=field(f,76,old?.materials.orEmpty(),true)
        val risks=field(f,77,old?.risks.orEmpty(),true)
        val quality=field(f,78,old?.quality.orEmpty(),true)
        val progress=field(f,79,(old?.progress ?: 0).toString()).apply { inputType=android.text.InputType.TYPE_CLASS_NUMBER }
        val actualStart=dateField(f,80,old?.actualStart.orEmpty(),optional=true)
        val actualEnd=dateField(f,81,old?.actualEnd.orEmpty(),optional=true)
        val notes=field(f,20,old?.notes.orEmpty(),true)
        val selected=taskDependencies.filter { it.taskId==old?.id }.map{it.predecessorId}.toMutableSet()
        val dependencyButton=button(t(83)+" ("+selected.size+")") {
            val project=projects.getOrNull(p.selectedItemPosition)?.id ?: return@button
            val candidates=tasks.filter { it.projectId==project && it.id!=old?.id }
            val chosen=BooleanArray(candidates.size){candidates[it].id in selected}
            workDialog().setTitle(t(83)).setMultiChoiceItems(candidates.map{it.title+" · "+it.startDate}.toTypedArray(),chosen){_,i,checked -> chosen[i]=checked}
                .setNegativeButton(t(14),null).setPositiveButton(t(13)){_,_ ->
                    selected.clear(); candidates.forEachIndexed{i,v->if(chosen[i]) selected.add(v.id)}
                    // Refresh this button's label without rebuilding the form.
                    f.findViewWithTag<Button>("dependencies").text=t(83)+" ("+selected.size+")"
                }.show()
        }.apply { tag="dependencies" }
        f.addView(dependencyButton)
        dialog(64,f,remove=old?.let{v->DeleteRecord(v.title){dao.deleteTaskRecord(v.id)}}) {
            val project=projects[p.selectedItemPosition].id
            val name=title.text.toString().trim()
            val a=start.text.toString(); val b=end.text.toString()
            val workerIds=assigned()
            val value=(old ?: SiteTask(projectId=project,title=name,startDate=a,endDate=b)).copy(
                projectId=project,workerId=workerIds.firstOrNull(),title=name,
                startDate=a,endDate=b,status=TaskRules.statuses[state.selectedItemPosition],notes=notes.text.toString().trim(),modifiedAt=Instant.now().toString(),
                resources=resources.text.toString().trim(),materials=materials.text.toString().trim(),risks=risks.text.toString().trim(),quality=quality.text.toString().trim(),
                progress=if(state.selectedItemPosition==3) 100 else progress.text.toString().toIntOrNull() ?: -1,
                actualStart=actualStart.text.toString().trim().ifBlank { null },actualEnd=actualEnd.text.toString().trim().ifBlank { null })
            if(!TaskRules.valid(value)) invalid()
            else if(!TaskRules.validDependencies(value,selected.toList(),tasks,taskDependencies)) { Toast.makeText(this,t(85),Toast.LENGTH_LONG).show(); false }
            else { val ids=selected.toList();val areaId=area(); refresh { dao.saveTaskInArea(value,old!=null,ids,workerIds.drop(1),areaId) }; true }
        }
    }
    private fun exportTasks(values:List<SiteTask>) {
        if(values.isEmpty())return
        val rows=values.toList();val projectNames=projects.associate{it.id to it.name}
        val areaNames=taskAreaIds.mapValues{(_,id)->projectAreas.firstOrNull{it.id==id}?.name.orEmpty()}
        val workerNames=workers.associate{it.id to it.name}
        val assignedWorkers=taskWorkerIds.toMap()
        val titles=tasks.associate{it.id to it.title}
        val deps=taskDependencies.toList()
        withPdfLanguage{lang->
            val file=File(cacheDir,"tasks-"+java.util.UUID.randomUUID()+".pdf")
            val exportName = SiteExportName.create(exportProjectName(rows.map { it.projectId },lang), Labels.text(lang,63), LocalDate.now())
            busy=true
            worker.execute{
                val result=runCatching{
                    fun tr(k:Int)=Labels.text(lang,k)
                    EstimatePdf.write(file,buildList {
                        add(tr(63))
                        for(v in rows){
                            add(listOf(v.title,projectNames[v.projectId].orEmpty(),areaNames[v.id].orEmpty()).filter{it.isNotBlank()}.joinToString(" · "))
                            add(v.startDate+" — "+v.endDate+" · "+v.progress+"%")
                            add(tr(65)+": "+tr(66+TaskRules.statuses.indexOf(v.status)))
                            assignmentIds(v.workerId,assignedWorkers[v.id].orEmpty()).mapNotNull{workerNames[it]}
                                .joinToString(", ").takeIf{it.isNotBlank()}?.let{add(tr(43)+": "+it)}
                            v.actualStart?.let{add(tr(80)+": "+it)}
                            v.actualEnd?.let{add(tr(81)+": "+it)}
                            for((key,value) in listOf(20 to v.notes,75 to v.resources,76 to v.materials,77 to v.risks,78 to v.quality))
                                if(value.isNotBlank())add(tr(key)+": "+value)
                            val predecessors=deps.filter{it.taskId==v.id}.mapNotNull{titles[it.predecessorId]}
                            if(predecessors.isNotEmpty())add(tr(83)+": "+predecessors.joinToString(", "))
                        }
                    },profile=PdfProfile.read(prefs,lang))
                }
                runOnUiThread{
                    busy=false
                    if(isDestroyed || isFinishing){file.delete();return@runOnUiThread}
                    if(result.isSuccess)previewPdf(file,exportName=exportName) else {file.delete();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
                }
            }
        }
    }
    private fun showGantt(values:List<SiteTask>) {
        val selected=values.toList()
        val timeline=GanttView(this,selected,tasks,taskDependencies,language)
        val horizontal=HorizontalScrollView(this).apply { addView(timeline) }
        val vertical=ScrollView(this).apply { addView(horizontal) }
        workDialog().setTitle(t(82)).setView(vertical).setPositiveButton(t(14),null).show()
    }
    private fun estimateScreen() {
        body.addView(label(t(86),22f))
        val selected=estimates.find { it.id==selectedEstimateId }
        if(selected==null) {
            body.addView(addEntryButton(t(87)) { estimateDialog(null) })
            estimateProjectFilter()
            val shown=estimates.filter{estimateProjectId==null || it.projectId==estimateProjectId}
            if(shown.isEmpty()) body.addView(label(t(15)))
            shown.forEach { e ->
                val sum=EstimateMath.total(estimateLines.filter { it.estimateId==e.id },e.currency)
                card(e.title, listOf(projects.find { it.id==e.projectId }?.name.orEmpty(),e.date,EstimateMath.money(sum.gross,e.currency)).joinToString("\n")) { selectedEstimateId=e.id; render() }
                val rows=estimateLines.filter{it.estimateId==e.id}
                body.addView(pdfAction(enabled=rows.isNotEmpty()){chooseEstimatePdf(e,rows)})
            }
            return
        }
        body.addView(button("‹ "+t(86)) { selectedEstimateId=null; render() })
        body.addView(label(selected.title,22f))
        body.addView(editEntryButton(t(87)) { estimateDialog(selected) })
        body.addView(addEntryButton(t(88)) { estimateLineDialog(selected,null) })
        body.addView(button(t(110)) { changeEstimateId=selected.id; estimateProjectId=selected.projectId; screen=7; render() })
        val lines=estimateLines.filter { it.estimateId==selected.id }
        val sum=EstimateMath.total(lines,selected.currency)
        fun amount(value:java.math.BigDecimal)=EstimateMath.money(value,selected.currency)
        for((key,value) in listOf(96 to sum.cost,99 to sum.net,100 to sum.vat,101 to sum.gross,102 to sum.profit))
            body.addView(label(t(key)+": "+amount(value)))
        body.addView(pdfAction(t(104),lines.isNotEmpty()) { exportEstimate(selected,lines,false) })
        body.addView(pdfAction(t(103),lines.isNotEmpty()) { exportEstimate(selected,lines,true) })
        lines.forEach { line ->
            val a=requireNotNull(EstimateMath.amounts(line,selected.currency))
            card(line.description,t(89+EstimateMath.categories.indexOf(line.category))+" · "+line.quantity+" "+line.unit+"\n"+amount(a.net)+" + "+t(98)+" "+line.vatPercent+"%",editable=true) { estimateLineDialog(selected,line) }
            body.addView(button(t(34)) {
                workDialog().setMessage(t(105)).setNegativeButton(t(14),null).setPositiveButton(t(34)){_,_ -> refresh { check(dao.deleteEstimateLine(line.id,selected.id)==1) }}.show()
            })
        }
    }
    private fun estimateProjectFilter() {
        body.addView(button(projects.find{it.id==estimateProjectId}?.name ?: t(31)){
            workDialog().setTitle(t(1)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()){_,i->
                estimateProjectId=projects.getOrNull(i-1)?.id;render()
            }.show()
        })
    }
    private fun estimateDialog(old:Estimate?) {
        if(projects.isEmpty()) { Toast.makeText(this,t(16),Toast.LENGTH_LONG).show(); return }
        val f=form(); val p=spinner(f,1,projects.map { it.name+" · "+it.street },projects.indexOfFirst { it.id==(old?.projectId ?: estimateProjectId) })
        val name=field(f,7,old?.title.orEmpty())
        val currency=spinner(f,106,EstimateMath.currencies,EstimateMath.currencies.indexOf(old?.currency ?: defaultCurrency()))
        if(old!=null && (estimateLines.any{it.estimateId==old.id} || changes.any{it.estimateId==old.id})) currency.isEnabled=false
        if(old!=null && changes.any{it.estimateId==old.id}) p.isEnabled=false
        val date=dateField(f,12,old?.date ?: LocalDate.now().toString())
        val valid=dateField(f,107,old?.validUntil.orEmpty(),optional=true)
        val terms=field(f,108,old?.terms.orEmpty(),true)
        dialog(87,f,remove=old?.let{v->DeleteRecord(v.title){dao.deleteEstimate(v.id)}}) {
            val project=projects[p.selectedItemPosition].id
            val title=name.text.toString().trim(); val day=date.text.toString().trim()
            val value=(old ?: Estimate(projectId=project,title=title,date=day)).copy(projectId=project,title=title,date=day,currency=EstimateMath.currencies[currency.selectedItemPosition],validUntil=valid.text.toString().trim().ifBlank { null },terms=terms.text.toString().trim(),modifiedAt=Instant.now().toString())
            if(!EstimateMath.valid(value)) invalid()
            else { refresh { dao.saveEstimate(value,old!=null) }; true }
        }
    }
    private fun estimateLineDialog(estimate:Estimate,old:EstimateLine?) {
        val f=form()
        val category=spinner(f,109,EstimateMath.categories.indices.map { t(89+it) },EstimateMath.categories.indexOf(old?.category ?: "labor"))
        val description=field(f,7,old?.description.orEmpty())
        val quantity=field(f,94,old?.quantity ?: "1")
        val unit=field(f,95,old?.unit.orEmpty())
        val cost=field(f,96,old?.costPerUnit.orEmpty())
        val markup=field(f,97,old?.markupPercent ?: "0")
        val vat=field(f,98,old?.vatPercent.orEmpty())
        val summary=label("—",18f); f.addView(summary)
        fun candidate():EstimateLine? {
            val c=EstimateMath.categories.getOrNull(category.selectedItemPosition) ?: return null
            val q=EstimateMath.decimal(quantity.text.toString())?.toPlainString() ?: return null
            val price=EstimateMath.decimal(cost.text.toString())?.toPlainString() ?: return null
            val m=EstimateMath.decimal(markup.text.toString())?.toPlainString() ?: return null
            val tax=EstimateMath.decimal(vat.text.toString())?.toPlainString() ?: return null
            val desc=description.text.toString().trim(); val u=unit.text.toString().trim()
            return (old ?: EstimateLine(estimateId=estimate.id,description=desc,category=c,quantity=q,unit=u,costPerUnit=price,markupPercent=m,vatPercent=tax)).copy(description=desc,category=c,quantity=q,unit=u,costPerUnit=price,markupPercent=m,vatPercent=tax,modifiedAt=Instant.now().toString())
        }
        fun update() {
            val a=candidate()?.let { EstimateMath.amounts(it,estimate.currency) }
            summary.text=a?.let { t(101)+": "+EstimateMath.money(it.gross,estimate.currency) } ?: "—"
        }
        val watcher=object:android.text.TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { update() }
            override fun afterTextChanged(s:android.text.Editable?) {}
        }
        listOf(quantity,cost,markup,vat,description,unit).forEach { it.addTextChangedListener(watcher) }
        summary.post { update() }
        dialog(88,f) {
            val value=candidate()
            if(value==null || EstimateMath.amounts(value,estimate.currency)==null) invalid()
            else { refresh { dao.saveEstimateLine(value,old!=null) }; true }
        }
    }
    private fun chooseEstimatePdf(estimate:Estimate,lines:List<EstimateLine>){
        workDialog().setTitle(t(36)).setItems(arrayOf(t(104),t(103))){_,i->
            exportEstimate(estimate,lines,i==1)
        }.setNegativeButton(t(14),null).show()
    }
    private fun exportEstimate(estimate:Estimate,lines:List<EstimateLine>,offer:Boolean) {
        withPdfLanguage{chosen->exportEstimate(estimate,lines,offer,chosen)}
    }
    private fun exportEstimate(estimate:Estimate,lines:List<EstimateLine>,offer:Boolean,lang:String) {
        val project=projects.find { it.id==estimate.projectId } ?: return
        val client=clients.find { it.id==project.clientId }
        val file=File(cacheDir,(if(offer) "offer-" else "estimate-")+java.util.UUID.randomUUID()+".pdf")
        val exportName = SiteExportName.create(project.name, Labels.text(lang,if(offer)103 else 104).removeSuffix(" PDF"), LocalDate.now())
        busy=true
        worker.execute {
            val result=runCatching { EstimatePdf.write(file,EstimateDocument.create(estimate,lines,project,client,lang,offer),profile=PdfProfile.read(prefs,lang)) }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing) { file.delete(); return@runOnUiThread }
                if(result.isSuccess) previewPdf(file,exportName=exportName) else { file.delete(); Toast.makeText(this,t(18),Toast.LENGTH_LONG).show() }
            }
        }
    }
    private fun changeScreen() {
        body.addView(label(t(110),22f))
        val estimate=estimates.find { it.id==changeEstimateId }
        if(estimate==null) {
            estimateProjectFilter()
            val shown=estimates.filter{estimateProjectId==null || it.projectId==estimateProjectId}
            if(shown.isEmpty()) body.addView(label(t(15)))
            shown.forEach { e -> card(e.title,projects.find{it.id==e.projectId}?.name.orEmpty()) { changeEstimateId=e.id; render() } }
            return
        }
        body.addView(button("‹ "+t(86)) { changeEstimateId=null; render() })
        body.addView(label(estimate.title,20f))
        val baseline=EstimateMath.total(estimateLines.filter{it.estimateId==estimate.id},estimate.currency)
        val approved=ChangeRules.total(changes,estimate.id,estimate.currency,"approved")
        val proposed=ChangeRules.total(changes,estimate.id,estimate.currency,"proposed")
        fun money(v:java.math.BigDecimal)=EstimateMath.money(v,estimate.currency)
        body.addView(label(t(123)+": "+money(baseline.gross)))
        body.addView(label(t(124)+": "+money(approved.gross)))
        body.addView(label(t(125)+": "+money(proposed.gross)))
        body.addView(label(t(126)+": "+money(baseline.gross+approved.gross),20f))
        body.addView(addEntryButton(t(111)) { changeDialog(estimate,null) })
        val shown=changes.filter{it.estimateId==estimate.id}
        if(shown.isEmpty()) body.addView(label(t(15)))
        shown.forEach { value ->
            val a=requireNotNull(ChangeRules.amount(value))
            card(value.title,listOf(t(112+ChangeRules.kinds.indexOf(value.kind)),t(114+ChangeRules.statuses.indexOf(value.status)),value.date,money(a.gross),value.description,value.decidedBy,value.decisionReference).filter{it.isNotBlank()}.joinToString("\n")) {
                if(ChangeRules.next(value).isNotEmpty()) changeDialog(estimate,value) else exportChange(estimate,value)
            }
            body.addView(pdfAction() { exportChange(estimate,value) })
        }
    }
    private fun changeDialog(estimate:Estimate,old:ChangeOrder?) {
        val allowed=ChangeRules.next(old)
        if(allowed.isEmpty()) return
        val f=form()
        val title=field(f,7,old?.title.orEmpty())
        val description=field(f,118,old?.description.orEmpty(),true)
        val kind=spinner(f,109,ChangeRules.kinds.indices.map { t(112+it) },ChangeRules.kinds.indexOf(old?.kind ?: "extra"))
        val date=dateField(f,12,old?.date ?: LocalDate.now().toString())
        val net=field(f,119,old?.net.orEmpty())
        val vat=field(f,98,old?.vatPercent.orEmpty())
        val status=spinner(f,65,allowed.map { t(114+ChangeRules.statuses.indexOf(it)) },0)
        val decision=dateField(f,120,old?.decisionDate.orEmpty(),optional=true)
        val person=field(f,121,old?.decidedBy.orEmpty())
        val reference=field(f,122,old?.decisionReference.orEmpty(),true)
        if(old?.status=="proposed") { listOf(title,description,kind,date,net,vat).forEach { it.isEnabled=false } }
        fun candidate():ChangeOrder? {
            val price=ChangeRules.signed(net.text.toString())?.toPlainString() ?: return null
            val rate=EstimateMath.decimal(vat.text.toString())?.toPlainString() ?: return null
            val st=allowed.getOrNull(status.selectedItemPosition) ?: return null
            val k=ChangeRules.kinds.getOrNull(kind.selectedItemPosition) ?: return null
            val n=title.text.toString().trim(); val d=description.text.toString().trim(); val day=date.text.toString().trim()
            val final=st in listOf("approved","rejected")
            return (old ?: ChangeOrder(estimateId=estimate.id,title=n,description=d,kind=k,date=day,net=price,vatPercent=rate,currency=estimate.currency)).copy(
                title=n,description=d,kind=k,date=day,net=price,vatPercent=rate,status=st,
                decisionDate=if(final) decision.text.toString().trim().ifBlank { null } else null,
                decidedBy=if(final) person.text.toString().trim() else "",decisionReference=if(final) reference.text.toString().trim() else "",modifiedAt=Instant.now().toString())
        }
        val sum=label("—",18f); f.addView(sum)
        fun update() { sum.text=candidate()?.let(ChangeRules::amount)?.let { t(101)+": "+EstimateMath.money(it.gross,estimate.currency) } ?: "—" }
        val watcher=object:android.text.TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { update() }
            override fun afterTextChanged(s:android.text.Editable?) {}
        }
        listOf(net,vat).forEach { it.addTextChangedListener(watcher) }
        sum.post { update() }
        dialog(111,f,remove=old?.let{v->DeleteRecord(v.title){dao.deleteChange(v.id)}}) {
            val value=candidate()
            if(value==null || !ChangeRules.valid(value) || !ChangeRules.transition(old,value)) invalid()
            else { refresh { dao.saveChange(value,old!=null) }; true }
        }
    }
    private fun exportChange(estimate:Estimate,value:ChangeOrder) {
        withPdfLanguage{chosen->exportChange(estimate,value,chosen)}
    }
    private fun exportChange(estimate:Estimate,value:ChangeOrder,lang:String) {
        val project=projects.find { it.id==estimate.projectId } ?: return
        val client=clients.find { it.id==project.clientId }
        val file=File(cacheDir,"change-"+java.util.UUID.randomUUID()+".pdf")
        val exportName = SiteExportName.create(project.name, Labels.text(lang,110), LocalDate.now())
        busy=true
        worker.execute {
            val result=runCatching { EstimatePdf.write(file,ChangeDocument.create(estimate,value,project,client,lang),profile=PdfProfile.read(prefs,lang)) }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing) { file.delete(); return@runOnUiThread }
                if(result.isSuccess) previewPdf(file,exportName=exportName) else { file.delete(); Toast.makeText(this,t(18),Toast.LENGTH_LONG).show() }
            }
        }
    }
    private fun financeScreen() {
        body.addView(label(t(128),22f))
        val project=projects.find{it.id==financeProjectId}
        body.addView(button(project?.name ?: t(1)) {
            workDialog().setTitle(t(1)).setItems(projects.map{it.name+" · "+it.street}.toTypedArray()){_,i->
                financeProjectId=projects[i].id; financeEstimateId=null; render()
            }.show()
        })
        if(project==null) { body.addView(label(t(16))); return }
        body.addView(button(financeCurrency) {
            workDialog().setTitle(t(106)).setItems(EstimateMath.currencies.toTypedArray()){_,i->
                financeCurrency=EstimateMath.currencies[i]; financeEstimateId=null; render()
            }.show()
        })
        val eligible=estimates.filter{it.projectId==project.id && it.currency==financeCurrency}
        val estimate=eligible.find{it.id==financeEstimateId}
        body.addView(button(estimate?.title ?: t(137)) {
            workDialog().setTitle(t(137)).setItems((listOf(t(138))+eligible.map{it.title+" · "+it.date}).toTypedArray()){_,i->
                financeEstimateId=eligible.getOrNull(i-1)?.id; render()
            }.show()
        })
        val selected=FinanceMath.select(financialEntries,project.id,financeCurrency)
        val balance=FinanceMath.balance(selected,project.id,financeCurrency)
        fun money(v:java.math.BigDecimal)=EstimateMath.money(v,financeCurrency)
        body.addView(label(t(129)+": "+money(balance.income.net)))
        body.addView(label(t(130)+": "+money(balance.expense.net)))
        body.addView(label(t(131)+": "+money(balance.net),22f))
        body.addView(label(t(132)+": "+money(balance.gross)))
        body.addView(label(t(133)+": "+(balance.margin?.toPlainString()?.plus("%") ?: "—")))
        if(estimate!=null) {
            val plan=EstimateMath.total(estimateLines.filter{it.estimateId==estimate.id},financeCurrency)
            val approved=ChangeRules.total(changes,estimate.id,financeCurrency,"approved")
            body.addView(label(t(139)+": "+money(plan.cost)))
            body.addView(label(t(140)+": "+money(plan.cost-balance.expense.net)))
            body.addView(label(t(126)+": "+money(plan.gross+approved.gross)))
        }
        body.addView(label(t(141),14f))
        body.addView(addEntryButton(t(134)) { financialDialog(project,null) })
        body.addView(button(t(144)) {
            pendingScanProjectId=project.id; pendingScanCurrency=financeCurrency
            choosePhotoSource(104)
        })
        body.addView(pdfAction(enabled=selected.isNotEmpty()) { exportFinance(project,selected,estimate) })
        selected.forEach { entry ->
            val total=requireNotNull(FinanceMath.money(entry.net,entry.currency))+requireNotNull(FinanceMath.money(entry.vat,entry.currency))
            card(entry.description,listOf(entry.date,t(129+FinanceMath.directions.indexOf(entry.direction)),entry.counterparty,money(total),entry.reference).filter{it.isNotBlank()}.joinToString("\n"),editable=true) { financialDialog(project,entry) }
            val receiptAction=button(t(135)+" ("+receipts.count{it.entryId==entry.id}+")") { receiptDialog(entry) }
            if(entry.direction=="expense"){
                val actions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
                actions.addView(receiptAction,LinearLayout.LayoutParams(0,-2,1f))
                actions.addView(button(t(34)){confirmRecordDeletion(financialDeletion(entry))}.apply{
                    contentDescription=t(34)+" · "+entry.description
                },LinearLayout.LayoutParams(0,-2,1f).apply{marginStart=dp(8)})
                body.addView(actions)
            }else body.addView(receiptAction)
        }
    }
    private fun financialDeletion(entry:FinancialEntry)=DeleteRecord(entry.description+" · "+entry.date,
        receipts.count{it.entryId==entry.id}){dao.deleteFinancialRecord(entry.id)}

    private fun financialDialog(project:Project,old:FinancialEntry?,scan:ByteArray?=null,proposal:ReceiptParser.Suggestion?=null,recognized:String?=null,scanCurrency:String?=null) {
        val f=form()
        val currency=old?.currency ?: scanCurrency ?: financeCurrency
        if(scan!=null) {
            f.addView(label(t(145),16f))
            f.addView(label(t(106)+": "+currency))
            proposal?.gross?.let { f.addView(label(t(101)+": "+it+" "+(proposal.currency ?: ""))) }
            proposal?.currency?.takeIf{it!=currency}?.let { f.addView(label(t(148)+": "+it+" / "+currency)) }
            if(!recognized.isNullOrBlank()) f.addView(button(t(146)) {
                val text=TextView(this).apply { setText(recognized); setTextIsSelectable(true); setPadding(dp(16),dp(8),dp(16),dp(8)) }
                workDialog().setTitle(t(146)).setView(ScrollView(this).apply { addView(text) }).setPositiveButton(t(14),null).show()
            })
        }
        val usable=proposal?.takeIf { it.currency==currency }
        val direction=spinner(f,65,FinanceMath.directions.indices.map{t(129+it)},FinanceMath.directions.indexOf(old?.direction ?: "expense"))
        if(scan!=null) direction.isEnabled=false
        val category=spinner(f,109,EstimateMath.categories.indices.map{t(89+it)},EstimateMath.categories.indexOf(old?.category ?: "other"))
        val description=field(f,7,old?.description.orEmpty())
        val date=dateField(f,12,old?.date ?: if(scan!=null) proposal?.date.orEmpty() else LocalDate.now().toString())
        val party=field(f,142,old?.counterparty.orEmpty())
        val reference=field(f,143,old?.reference.orEmpty())
        val net=field(f,99,old?.net ?: usable?.net.orEmpty())
        val vat=field(f,100,old?.vat ?: usable?.vat.orEmpty())
        val confirmed=if(scan!=null) checkBox().apply { text=t(149); f.addView(this) } else null
        dialog(134,f,remove=old?.let(::financialDeletion)) {
            val n=EstimateMath.decimal(net.text.toString())?.toPlainString()
            val tax=EstimateMath.decimal(vat.text.toString())?.toPlainString()
            if(n==null || tax==null || confirmed?.isChecked==false) invalid()
            else {
                val d=direction.selectedItemPosition; val c=category.selectedItemPosition
                val name=description.text.toString().trim(); val day=date.text.toString().trim()
                val value=(old ?: FinancialEntry(projectId=project.id,direction=FinanceMath.directions[d],category=EstimateMath.categories[c],date=day,description=name,counterparty="",reference="",currency=currency,net=n,vat=tax)).copy(
                    direction=FinanceMath.directions[d],category=EstimateMath.categories[c],date=day,description=name,counterparty=party.text.toString().trim(),reference=reference.text.toString().trim(),net=n,vat=tax,modifiedAt=Instant.now().toString())
                if(!FinanceMath.valid(value)) invalid() else {
                    refresh { if(scan!=null) dao.saveScannedExpense(value,scan) else dao.saveFinancial(value,old!=null) }; true
                }
            }
        }
    }
    private fun receiptDialog(entry:FinancialEntry) {
        val existing=receipts.filter{it.entryId==entry.id}
        val options=listOf(t(136))+existing.mapIndexed{i,_->t(135)+" "+(i+1)}
        workDialog().setTitle(t(135)).setItems(options.toTypedArray()){_,i->
            if(i==0) {
                if(existing.size>=20) { Toast.makeText(this,t(18),Toast.LENGTH_LONG).show(); return@setItems }
                pendingReceiptId=entry.id
                choosePhotoSource(103)
            } else showReceipt(existing[i-1])
        }.setNegativeButton(t(14),null).show()
    }
    private fun showReceipt(info:ReceiptInfo) {
        busy=true
        worker.execute {
            val result=runCatching { PhotoMarkupRenderer.renderBitmap(dao,"receipt",info.id) }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing) { result.getOrNull()?.recycle(); return@runOnUiThread }
                result.onSuccess { bitmap ->
                    val img=ImageView(this).apply{setImageBitmap(bitmap);adjustViewBounds=true;contentDescription=t(135)}
                    val dlg=workDialog().setTitle(t(135)).setView(img).setNegativeButton(t(14),null).setPositiveButton(t(287)){_,_->editPhoto("receipt",info.id)}.setNeutralButton(t(34)){_,_->
                        workDialog().setMessage(t(35)).setNegativeButton(t(14),null).setPositiveButton(t(34)){_,_->refresh{check(dao.deleteReceipt(info.id,info.entryId)==1)}}.show()
                    }.create()
                    dlg.setOnDismissListener{img.setImageDrawable(null);bitmap.recycle()}; dlg.show()
                }.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun exportFinance(project:Project,selected:List<FinancialEntry>,estimate:Estimate?) {
        withPdfLanguage{chosen->exportFinance(project,selected,estimate,chosen)}
    }
    private fun exportFinance(project:Project,selected:List<FinancialEntry>,estimate:Estimate?,lang:String) {
        val currency=financeCurrency
        val lines=estimateLines.toList(); val orders=changes.toList()
        val file=File(cacheDir,"finance-"+java.util.UUID.randomUUID()+".pdf")
        val exportName = SiteExportName.create(project.name, Labels.text(lang,128), LocalDate.now())
        busy=true
        worker.execute {
            val result=runCatching { EstimatePdf.write(file,FinanceDocument.create(project,currency,selected,estimate,lines,orders,lang),profile=PdfProfile.read(prefs,lang)) }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing) { file.delete(); return@runOnUiThread }
                if(result.isSuccess) previewPdf(file,exportName=exportName) else { file.delete(); Toast.makeText(this,t(18),Toast.LENGTH_LONG).show() }
            }
        }
    }
    private fun safetyScreen() {
        body.addView(label(t(153),22f))
        val round=safetyRounds.find{it.id==selectedSafetyId}
        if(round==null) {
            body.addView(addEntryButton(t(154)) { safetyRoundDialog(null) })
            body.addView(button(projects.find{it.id==safetyProjectId}?.name ?: t(31)) {
                workDialog().setTitle(t(1)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()){_,i->
                    safetyProjectId=projects.getOrNull(i-1)?.id; render()
                }.show()
            })
            val shown=safetyRounds.filter{safetyProjectId==null || it.projectId==safetyProjectId}
            val open=SafetyRules.openFindings(safetyRounds,safetyFindings,safetyProjectId)
            body.addView(button(t(189)+" ("+open.size+")") { showOpenSafety(open) })
            if(safetyProjectId!=null) for(method in SafetyRules.methods) {
                val history=SafetyRules.history(safetyRounds,safetyCounts,requireNotNull(safetyProjectId),method)
                if(history.isNotEmpty()) body.addView(button(t(188)+" · "+method) { showSafetyHistory(history) })
            }
            if(shown.isEmpty()) body.addView(label(t(15)))
            shown.forEach { r ->
                val score=SafetyRules.score(safetyCounts.filter{it.roundId==r.id})
                card(r.method+" · "+r.date,listOf(projects.find{it.id==r.projectId}?.name.orEmpty(),r.scope,score.percent?.toPlainString()?.plus("%") ?: "—").joinToString("\n")) { selectedSafetyId=r.id; render() }
                body.addView(pdfAction(){exportSafety(r,safetyCounts.filter{it.roundId==r.id},safetyFindings.filter{it.roundId==r.id})})
            }
            return
        }
        body.addView(button("‹ "+t(153)) { selectedSafetyId=null; render() })
        body.addView(label(round.method+" · "+round.date,20f))
        val counts=safetyCounts.filter{it.roundId==round.id}
        val findings=safetyFindings.filter{it.roundId==round.id}
        val score=SafetyRules.score(counts)
        body.addView(label(t(159)+": "+(score.percent?.toPlainString()?.plus("%") ?: "—"),24f))
        body.addView(label(t(157)+": "+score.correct+" · "+t(158)+": "+score.incorrect))
        body.addView(label(t(184),14f))
        body.addView(editEntryButton(t(154)) { safetyRoundDialog(round) })
        body.addView(addEntryButton(t(155)) { safetyCountDialog(round,null) })
        body.addView(addEntryButton(t(172)) { safetyFindingDialog(round,null) })
        body.addView(pdfAction() { exportSafety(round,counts,findings) })
        for(category in SafetyRules.categories(round.method)) {
            val group=counts.filter{it.category==category}
            val s=SafetyRules.score(group)
            body.addView(label(t(SafetyRules.categoryKey(round.method,category))+": "+s.correct+" / "+s.incorrect+" · "+(s.percent?.toPlainString()?.plus("%") ?: "—")))
            group.forEach { value -> card(value.zone,t(157)+": "+value.correct+" · "+t(158)+": "+value.incorrect,editable=true) { safetyCountDialog(round,value) } }
        }
        body.addView(label(t(173)+" ("+findings.count{it.closedDate==null}+")",20f))
        findings.forEach { finding ->
            card(finding.description,listOf(finding.zone,t(SafetyRules.categoryKey(round.method,finding.category)),finding.responsible,finding.action,finding.dueDate.orEmpty(),if(finding.immediateDanger) t(179) else "",if(SafetyRules.overdue(finding,LocalDate.now())) t(74) else "",finding.closedDate?.let{t(180)+": "+it} ?: t(182),finding.closureNote).filter{it.isNotBlank()}.joinToString("\n")) { safetyFindingDialog(round,finding) }
            body.addView(button(t(186)+" ("+safetyPhotos.count{it.findingId==finding.id && it.phase=="before"}+")") { safetyPhotoDialog(finding,"before") })
            body.addView(button(t(187)+" ("+safetyPhotos.count{it.findingId==finding.id && it.phase=="after"}+")") { safetyPhotoDialog(finding,"after") })
        }
    }
    private fun safetyRoundDialog(old:SafetyRound?) {
        if(projects.isEmpty()) { Toast.makeText(this,t(16),Toast.LENGTH_LONG).show(); return }
        val f=form()
        val p=spinner(f,1,projects.map{it.name+" · "+it.street},projects.indexOfFirst{it.id==(old?.projectId ?: safetyProjectId)})
        val method=spinner(f,183,SafetyRules.methods,SafetyRules.methods.indexOf(old?.method ?: "TR2010"))
        if(old!=null) { p.isEnabled=false; method.isEnabled=false }
        val date=dateField(f,12,old?.date ?: LocalDate.now().toString())
        if(old!=null) date.isEnabled=false
        val people=field(f,174,old?.participants.orEmpty(),true)
        val scope=field(f,175,old?.scope.orEmpty(),true)
        val notes=field(f,20,old?.notes.orEmpty(),true)
        dialog(154,f,remove=old?.let{v->DeleteRecord(v.method+" · "+v.date){dao.deleteSafetyRound(v.id)}}) {
            val value=(old ?: SafetyRound(projectId=projects[p.selectedItemPosition].id,method=SafetyRules.methods[method.selectedItemPosition],date=date.text.toString().trim(),participants="",scope="")).copy(
                participants=people.text.toString().trim(),scope=scope.text.toString().trim(),notes=notes.text.toString().trim(),modifiedAt=Instant.now().toString())
            if(!SafetyRules.valid(value)) invalid() else { refresh { dao.saveSafetyRound(value,old!=null) }; true }
        }
    }
    private fun safetyCountDialog(round:SafetyRound,old:SafetyCount?) {
        val f=form(); val cats=SafetyRules.categories(round.method)
        val zone=field(f,156,old?.zone.orEmpty())
        val category=spinner(f,109,cats.map{t(SafetyRules.categoryKey(round.method,it))},cats.indexOf(old?.category))
        fun counter(key:Int,initial:Int):EditText {
            val id=View.generateViewId()
            f.addView(fieldLabel(t(key)).apply{labelFor=id})
            val line=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
            val value=EditText(this).apply{this.id=id;setText(initial.toString());inputType=android.text.InputType.TYPE_CLASS_NUMBER;setSingleLine(true);styleInput(this)}
            line.addView(button("−") { value.setText(((value.text.toString().toIntOrNull() ?: 0)-1).coerceIn(0,1000000).toString()) })
            line.addView(value,LinearLayout.LayoutParams(0,-2,1f))
            line.addView(button("+") { value.setText(((value.text.toString().toLongOrNull() ?: 0L)+1L).coerceIn(0L,1000000L).toString()) })
            f.addView(line); return value
        }
        val correct=counter(157,old?.correct ?: 0); val incorrect=counter(158,old?.incorrect ?: 0)
        dialog(155,f,remove=old?.let{v->DeleteRecord(v.zone){dao.deleteSafetyCount(v.id)}}) {
            val a=correct.text.toString().toIntOrNull(); val b=incorrect.text.toString().toIntOrNull()
            if(a==null || b==null) invalid() else {
                val name=zone.text.toString().trim(); val cat=cats[category.selectedItemPosition]
                val value=(old ?: SafetyCount(roundId=round.id,zone=name,category=cat,correct=a,incorrect=b)).copy(zone=name,category=cat,correct=a,incorrect=b,modifiedAt=Instant.now().toString())
                if(!SafetyRules.validCount(round,value) || safetyCounts.any{it.id!=value.id && it.roundId==round.id && it.zone==name && it.category==cat}) invalid()
                else { refresh{dao.saveSafetyCount(value,old!=null)}; true }
            }
        }
    }
    private fun safetyFindingDialog(round:SafetyRound,old:SafetyFinding?) {
        val f=form(); val cats=SafetyRules.categories(round.method)
        val zone=field(f,156,old?.zone.orEmpty())
        val category=spinner(f,109,cats.map{t(SafetyRules.categoryKey(round.method,it))},cats.indexOf(old?.category))
        val description=field(f,176,old?.description.orEmpty(),true)
        val action=field(f,177,old?.action.orEmpty(),true)
        val responsible=field(f,30,old?.responsible.orEmpty())
        val due=dateField(f,178,old?.dueDate.orEmpty(),optional=true)
        val immediate=checkBox().apply {text=t(179);isChecked=old?.immediateDanger ?: false;f.addView(this)}
        immediate.setOnCheckedChangeListener { _,checked -> if(checked) {due.setText(round.date); Toast.makeText(this,t(185),Toast.LENGTH_LONG).show()}; due.isEnabled=!checked }
        if(immediate.isChecked) due.isEnabled=false
        f.addView(label(t(185),14f))
        val closed=dateField(f,180,old?.closedDate.orEmpty(),optional=true)
        val closure=field(f,181,old?.closureNote.orEmpty(),true)
        dialog(172,f,remove=old?.let{v->DeleteRecord(v.description,safetyPhotos.count{it.findingId==v.id}){dao.deleteSafetyFindingRecord(v.id)}}) {
            val name=zone.text.toString().trim(); val cat=cats[category.selectedItemPosition]
            val value=(old ?: SafetyFinding(roundId=round.id,category=cat,zone=name,description="",action="",responsible="",dueDate=null,immediateDanger=false)).copy(
                zone=name,category=cat,description=description.text.toString().trim(),action=action.text.toString().trim(),responsible=responsible.text.toString().trim(),
                dueDate=due.text.toString().trim().ifBlank{null},immediateDanger=immediate.isChecked,closedDate=closed.text.toString().trim().ifBlank{null},closureNote=closure.text.toString().trim(),modifiedAt=Instant.now().toString())
            if(!SafetyRules.validFinding(round,value)) invalid() else {refresh{dao.saveSafetyFinding(value,old!=null)};true}
        }
    }
    private fun showOpenSafety(values:List<SafetyFinding>) {
        val f=form()
        if(values.isEmpty()) f.addView(label(t(15)))
        for(value in values) {
            val round=safetyRounds.find{it.id==value.roundId} ?: continue
            val site=projects.find{it.id==round.projectId}?.name.orEmpty()
            f.addView(label(listOf(site,round.method+" · "+round.date,value.zone,value.description,value.responsible,value.dueDate.orEmpty(),if(value.immediateDanger)t(179) else "",if(SafetyRules.overdue(value,LocalDate.now()))t(74) else "").filter{it.isNotBlank()}.joinToString("\n")))
            f.addView(button(t(172)) {
                selectedSafetyId=round.id
                render()
                safetyFindingDialog(round,value)
            })
        }
        workDialog().setTitle(t(189)).setView(ScrollView(this).apply{addView(f)}).setPositiveButton(t(14),null).show()
    }
    private fun showSafetyHistory(history:List<SafetyRules.HistoryPoint>) {
        val f=form()
        val latest=history.takeLast(52)
        f.addView(label(t(184),14f))
        f.addView(SafetyTrendView(this,latest),LinearLayout.LayoutParams(-1,dp(230)))
        for(point in latest.asReversed()) {
            f.addView(label(point.round.date+" · "+point.round.scope+" · "+(point.score.percent?.toPlainString()?.plus("%") ?: "—")+" ("+point.score.correct+" / "+point.score.incorrect+")"))
        }
        workDialog().setTitle(t(188)+" · "+history.first().round.method).setView(ScrollView(this).apply{addView(f)}).setPositiveButton(t(14),null).show()
    }
    private fun safetyPhotoDialog(finding:SafetyFinding,phase:String) {
        val key=if(phase=="before") 186 else 187
        val existing=safetyPhotos.filter{it.findingId==finding.id && it.phase==phase}
        workDialog().setTitle(t(key)).setItems((listOf(t(33))+existing.mapIndexed{i,p->t(key)+" "+(i+1)+" · "+p.createdAt.take(10)}).toTypedArray()){_,i->
            if(i==0) {
                if(existing.size>=20) {Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return@setItems}
                pendingSafetyFinding=finding.id; pendingSafetyPhase=phase
                choosePhotoSource(105)
            } else showSafetyPhoto(existing[i-1])
        }.setNegativeButton(t(14),null).show()
    }
    private fun showSafetyPhoto(info:SafetyPhotoInfo) {
        busy=true
        worker.execute {
            val result=runCatching {PhotoMarkupRenderer.renderBitmap(dao,"safety",info.id)}
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing) {result.getOrNull()?.recycle();return@runOnUiThread}
                result.onSuccess { bitmap ->
                    val img=ImageView(this).apply{setImageBitmap(bitmap);adjustViewBounds=true;contentDescription=t(if(info.phase=="before")186 else 187)}
                    val dlg=workDialog().setTitle(img.contentDescription).setView(img).setNegativeButton(t(14),null).setPositiveButton(t(287)){_,_->editPhoto("safety",info.id)}.setNeutralButton(t(34)){_,_->
                        workDialog().setMessage(t(35)).setNegativeButton(t(14),null).setPositiveButton(t(34)){_,_->refresh{check(dao.deleteSafetyPhoto(info.id,info.findingId)==1)}}.show()
                    }.create()
                    dlg.setOnDismissListener{img.setImageDrawable(null);bitmap.recycle()};dlg.show()
                }.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun exportSafety(round:SafetyRound,counts:List<SafetyCount>,findings:List<SafetyFinding>) {
        withPdfLanguage{chosen->exportSafety(round,counts,findings,chosen)}
    }
    private fun exportSafety(round:SafetyRound,counts:List<SafetyCount>,findings:List<SafetyFinding>,lang:String) {
        val project=projects.find{it.id==round.projectId} ?: return
        val file=File(cacheDir,"safety-"+java.util.UUID.randomUUID()+".pdf")
        val exportName = SiteExportName.create(project.name, Labels.text(lang,153), LocalDate.now())
        busy=true
        worker.execute {
            val result=runCatching {
                val byId=findings.associateBy{it.id}
                val attached=dao.safetyPhotos().filter{it.findingId in byId}.sortedWith(compareBy<SafetyPhotoInfo>{it.findingId}.thenBy{if(it.phase=="before")0 else 1}.thenBy{it.createdAt})
                val images=attached.map { photo ->
                    val finding=byId.getValue(photo.findingId)
                    EstimatePdf.PhotoPage(Labels.text(lang,if(photo.phase=="before")186 else 187)+" · "+finding.zone+" · "+finding.description.take(300)+" · "+photo.createdAt.take(10)+" · "+finding.id,PhotoMarkupRenderer.hasMarks(dao,"safety",photo.id)) { PhotoMarkupRenderer.renderBitmap(dao,"safety",photo.id) }
                }
                EstimatePdf.write(file,SafetyDocument.create(project,round,counts,findings,lang),images,profile=PdfProfile.read(prefs,lang))
            }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing) { file.delete();return@runOnUiThread }
                if(result.isSuccess) previewPdf(file,exportName=exportName) else {file.delete();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun purchaseScreen() {
        body.addView(label(t(190),22f))
        val selected=purchases.find{it.id==selectedPurchaseId}
        body.addView(button(t(381)){stockProjectId=selected?.projectId ?: purchaseProjectId;screen=16;render()})
        if(selected==null) {
            body.addView(addEntryButton(t(328)) { supplierDialog(null) })
            if(suppliers.isNotEmpty())body.addView(editEntryButton(t(191)) { supplierList() })
            body.addView(addEntryButton(t(192)) { purchaseDialog(null) })
            body.addView(button(projects.find{it.id==purchaseProjectId}?.name ?: t(31)) {
                workDialog().setTitle(t(1)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()){_,i->purchaseProjectId=projects.getOrNull(i-1)?.id;render()}.show()
            })
            val shown=purchases.filter{purchaseProjectId==null || it.projectId==purchaseProjectId}
            if(shown.isEmpty()) body.addView(label(t(15)))
            for(v in shown) {
                val rows=purchaseDeliveries.filter{it.purchaseId==v.id}
                val status=when {
                    v.status=="canceled" -> t(196)
                    v.status=="planned" -> t(66)
                    PurchaseRules.remaining(v,rows).signum()==0 -> t(200)
                    PurchaseRules.accepted(rows).signum()>0 -> t(199)
                    else -> t(195)
                }
                card(v.description,listOf(projects.find{it.id==v.projectId}?.name.orEmpty(),suppliers.find{it.id==v.supplierId}?.name.orEmpty(),status,v.quantity+" "+v.unit,v.expectedDate.orEmpty(),if(PurchaseRules.overdue(v,rows,LocalDate.now()))t(74) else "").filter{it.isNotBlank()}.joinToString("\n")){selectedPurchaseId=v.id;render()}
                body.addView(pdfAction(){exportPurchase(v,rows)})
            }
            return
        }
        body.addView(button("‹ "+t(190)){selectedPurchaseId=null;render()})
        body.addView(label(selected.description,20f))
        val rows=purchaseDeliveries.filter{it.purchaseId==selected.id}
        val a=requireNotNull(PurchaseRules.amounts(selected))
        body.addView(label(t(94)+": "+selected.quantity+" "+selected.unit))
        body.addView(label(t(197)+": "+PurchaseRules.accepted(rows).stripTrailingZeros().toPlainString()+" "+selected.unit))
        body.addView(label(t(198)+": "+PurchaseRules.rejected(rows).stripTrailingZeros().toPlainString()+" "+selected.unit))
        body.addView(label(t(201)+": "+PurchaseRules.remaining(selected,rows).stripTrailingZeros().toPlainString()+" "+selected.unit))
        body.addView(label(t(99)+": "+EstimateMath.money(a.net,selected.currency)))
        body.addView(label(t(101)+": "+EstimateMath.money(a.gross,selected.currency)))
        body.addView(label(t(205),14f))
        if(PurchaseRules.next(selected,rows).isNotEmpty()) body.addView(editEntryButton(t(192)){purchaseDialog(selected)})
        if(PurchaseRules.next(selected,rows).isEmpty() && rows.isEmpty())
            body.addView(button(t(34)){confirmRecordDeletion(DeleteRecord(selected.description){dao.deletePurchase(selected.id)})})
        if(selected.status=="ordered" && PurchaseRules.remaining(selected,rows).signum()>0) body.addView(addEntryButton(t(193)){deliveryDialog(selected)})
        body.addView(pdfAction(){exportPurchase(selected,rows)})
        rows.forEach { d -> card(d.date+" · "+d.reference,t(197)+": "+d.accepted+" · "+t(198)+": "+d.rejected+"\n"+d.receivedBy+"\n"+d.notes){
            workDialog().setTitle(d.reference).setMessage(d.date+"\n"+d.receivedBy+"\n"+d.notes)
                .setPositiveButton(t(14),null).setNeutralButton(t(34)){_,_->
                    confirmRecordDeletion(DeleteRecord(d.date+" · "+d.reference){dao.deletePurchaseDelivery(d.id)})
                }.show()
        } }
    }
    private fun supplierList() {
        val records=suppliers.toList()
        editableDirectory(191,328,records.map{it.name},{supplierDialog(null)},{i->supplierDialog(records[i])})
    }
    private fun supplierDialog(old:Supplier?) {
        val f=form();val name=field(f,7,old?.name.orEmpty());val contact=field(f,8,old?.contact.orEmpty(),true);val reference=field(f,203,old?.reference.orEmpty())
        dialog(if(old==null)328 else 194,f,remove=old?.let{v->DeleteRecord(v.name){dao.deleteSupplier(v.id)}}) {
            val value=(old ?: Supplier(name="")).copy(name=name.text.toString().trim(),contact=contact.text.toString().trim(),reference=reference.text.toString().trim(),modifiedAt=Instant.now().toString())
            if(value.name.isBlank()) invalid() else {refresh{dao.saveSupplier(value,old!=null)};true}
        }
    }
    private fun purchaseDialog(old:PurchaseItem?) {
        if(projects.isEmpty() || suppliers.isEmpty()) {Toast.makeText(this,t(206),Toast.LENGTH_LONG).show();return}
        val rows=purchaseDeliveries.filter{it.purchaseId==old?.id}
        val allowed=PurchaseRules.next(old,rows)
        if(allowed.isEmpty()) return
        val f=form()
        val p=spinner(f,1,projects.map{it.name+" · "+it.street},projects.indexOfFirst{it.id==(old?.projectId ?: purchaseProjectId)})
        val s=spinner(f,191,suppliers.map{it.name},suppliers.indexOfFirst{it.id==old?.supplierId})
        val desc=field(f,7,old?.description.orEmpty());val qty=field(f,94,old?.quantity ?: "1");val unit=field(f,95,old?.unit.orEmpty())
        val cost=field(f,96,old?.unitCost.orEmpty());val vat=field(f,98,old?.vatPercent.orEmpty())
        val cur=spinner(f,106,EstimateMath.currencies,EstimateMath.currencies.indexOf(old?.currency ?: defaultCurrency()))
        val date=dateField(f,12,old?.date ?: LocalDate.now().toString());val expected=dateField(f,202,old?.expectedDate.orEmpty(),optional=true)
        val ref=field(f,203,old?.reference.orEmpty());val notes=field(f,20,old?.notes.orEmpty(),true)
        val state=spinner(f,65,allowed.map{when(it){"planned"->t(66);"ordered"->t(195);else->t(196)}},allowed.indexOf(old?.status ?: "planned"))
        if(old?.status=="ordered") listOf(p,s,desc,qty,unit,cost,vat,cur,date,ref).forEach{it.isEnabled=false}
        dialog(192,f,remove=old?.let{v->DeleteRecord(v.description){dao.deletePurchase(v.id)}}) {
            val q=EstimateMath.decimal(qty.text.toString())?.toPlainString();val c=EstimateMath.decimal(cost.text.toString())?.toPlainString();val tax=EstimateMath.decimal(vat.text.toString())?.toPlainString()
            if(q==null || c==null || tax==null) invalid() else {
                val v=(old ?: PurchaseItem(projectId="",supplierId="",description="",quantity=q,unit="",unitCost=c,vatPercent=tax,currency=defaultCurrency(),date="",expectedDate=null)).copy(
                    projectId=projects[p.selectedItemPosition].id,supplierId=suppliers[s.selectedItemPosition].id,description=desc.text.toString().trim(),quantity=q,unit=unit.text.toString().trim(),
                    unitCost=c,vatPercent=tax,currency=EstimateMath.currencies[cur.selectedItemPosition],date=date.text.toString().trim(),expectedDate=expected.text.toString().trim().ifBlank{null},
                    status=allowed[state.selectedItemPosition],reference=ref.text.toString().trim(),notes=notes.text.toString().trim(),modifiedAt=Instant.now().toString())
                if(!PurchaseRules.valid(v) || !PurchaseRules.transition(old,v,rows)) invalid() else {refresh{dao.savePurchase(v,old!=null)};true}
            }
        }
    }
    private fun deliveryDialog(purchase:PurchaseItem) {
        val f=form();val rows=purchaseDeliveries.filter{it.purchaseId==purchase.id}
        f.addView(label(t(201)+": "+PurchaseRules.remaining(purchase,rows).toPlainString()+" "+purchase.unit))
        val date=dateField(f,12,LocalDate.now().toString());val accepted=field(f,197,"0");val rejected=field(f,198,"0")
        val ref=field(f,203,"");val person=field(f,204,"");val notes=field(f,20,"",true)
        dialog(193,f) {
            val a=EstimateMath.decimal(accepted.text.toString())?.toPlainString();val r=EstimateMath.decimal(rejected.text.toString())?.toPlainString()
            if(a==null || r==null) invalid() else {
                val v=PurchaseDelivery(purchaseId=purchase.id,date=date.text.toString().trim(),accepted=a,rejected=r,reference=ref.text.toString().trim(),receivedBy=person.text.toString().trim(),notes=notes.text.toString().trim())
                if(!PurchaseRules.validDelivery(purchase,v,rows)) invalid() else {refresh{dao.receivePurchase(v)};true}
            }
        }
    }
    private fun exportPurchase(v:PurchaseItem,rows:List<PurchaseDelivery>) {
        withPdfLanguage{chosen->exportPurchase(v,rows,chosen)}
    }
    private fun exportPurchase(v:PurchaseItem,rows:List<PurchaseDelivery>,lang:String) {
        val project=projects.find{it.id==v.projectId} ?: return
        val supplier=suppliers.find{it.id==v.supplierId} ?: return
        val file=File(cacheDir,"purchase-"+java.util.UUID.randomUUID()+".pdf")
        val exportName = SiteExportName.create(project.name, Labels.text(lang,190), LocalDate.now())
        busy=true
        worker.execute {
            val result=runCatching{EstimatePdf.write(file,PurchaseDocument.create(project,supplier,v,rows,lang),profile=PdfProfile.read(prefs,lang))}
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing){file.delete();return@runOnUiThread}
                if(result.isSuccess) previewPdf(file,exportName=exportName) else {file.delete();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun siteDefectsScreen() {
        val copy=SiteDefectLabels.get(language)
        val projectNames=projects.associateBy{it.id}
        val workersById=workers.associateBy{it.id}
        val photoCounts=siteDefectPhotos.groupingBy{it.defectId}.eachCount()
        body.addView(label(copy.title,22f))
        body.addView(addEntryButton(t(209)){siteDefectDialog(null)})
        body.addView(button(projectNames[defectsProjectId]?.name ?: t(31)){
            val choices=projects.toList()
            workDialog().setTitle(t(1)).setItems((listOf(t(31))+choices.map{it.name+" · "+it.street}).toTypedArray()){_,i->
                defectsProjectId=choices.getOrNull(i-1)?.id;render()
            }.show()
        })
        val selectedProject=defectsProjectId
        val rows=siteDefects.filter{selectedProject==null || it.projectId==selectedProject}
        if(rows.isEmpty())body.addView(label(t(15)))
        for(row in rows){
            val summary=listOf(
                if(row.kind=="violation")copy.violation else copy.defect,
                projectNames[row.projectId]?.name.orEmpty(),row.location,row.date,
                assignmentIds(row.workerId,defectWorkerIds[row.id].orEmpty()).mapNotNull{workersById[it]?.name}
                    .joinToString(", ").ifBlank{t(71)},row.action,row.dueDate.orEmpty(),
                row.closedDate?.let{t(69)+" · "+it} ?: t(182),
            ).filter{it.isNotBlank()}.joinToString(" · ")
            card(row.description,summary,editable=true){siteDefectDialog(row)}
            body.addView(button(t(32)+" ("+(photoCounts[row.id] ?: 0)+")"){siteDefectPhotoList(row)})
            body.addView(button(t(34)){confirmRecordDeletion(siteDefectDeletion(row))})
        }
        val handoversById=handovers.associateBy{it.id}
        val linked=handoverDefects.mapNotNull{defect->handoversById[defect.handoverId]?.let{it to defect}}
            .filter{(handover,_)->selectedProject==null || handover.projectId==selectedProject}
        if(linked.isNotEmpty()){
            body.addView(label(t(207),20f))
            for((handover,defect) in linked){
                card(defect.description,listOf(handover.title,projectNames[handover.projectId]?.name.orEmpty(),defect.location)
                    .filter(String::isNotBlank).joinToString(" · ")){
                    selectedHandoverId=handover.id
                    handoverProjectId=handover.projectId
                    screen=11
                    render()
                }
            }
        }
    }

    private fun siteDefectDeletion(row:SiteDefect)=DeleteRecord(row.description,
        siteDefectPhotos.count{it.defectId==row.id}){dao.deleteSiteDefect(row.id)}

    private fun siteDefectDialog(old:SiteDefect?) {
        val projectsForDialog=projects.toList()
        if(projectsForDialog.isEmpty()){Toast.makeText(this,t(16),Toast.LENGTH_LONG).show();return}
        val copy=SiteDefectLabels.get(language)
        val f=form()
        val project=spinner(f,1,projectsForDialog.map{it.name+" · "+it.street},
            projectsForDialog.indexOfFirst{it.id==(old?.projectId ?: defectsProjectId)})
        val kind=spinner(f,SiteDefectLabels.CATEGORY,listOf(copy.defect,copy.violation),SiteDefectRules.kinds.indexOf(old?.kind ?: "defect"))
        val date=dateField(f,12,old?.date ?: LocalDate.now().toString())
        val location=field(f,156,old?.location.orEmpty())
        val description=field(f,176,old?.description.orEmpty(),true)
        val action=field(f,177,old?.action.orEmpty(),true)
        val people=workerPicker(f,30,assignmentIds(old?.workerId,defectWorkerIds[old?.id].orEmpty()))
        val due=dateField(f,178,old?.dueDate.orEmpty(),optional=true)
        val closed=dateField(f,180,old?.closedDate.orEmpty(),optional=true)
        dialog(209,f,remove=old?.let(::siteDefectDeletion)){
            val projectId=projectsForDialog.getOrNull(project.selectedItemPosition)?.id ?: return@dialog invalid()
            val category=SiteDefectRules.kinds.getOrNull(kind.selectedItemPosition) ?: return@dialog invalid()
            val workerIds=people()
            val value=(old ?: SiteDefect(projectId=projectId,date="",location="",description="")).copy(
                projectId=projectId,workerId=workerIds.firstOrNull(),
                kind=category,date=date.text.toString().trim(),location=location.text.toString().trim(),
                description=description.text.toString().trim(),action=action.text.toString().trim(),
                dueDate=due.text.toString().trim().ifBlank{null},closedDate=closed.text.toString().trim().ifBlank{null},
                modifiedAt=Instant.now().toString(),
            )
            if(!SiteDefectRules.valid(value))invalid()
            else {refresh{dao.saveSiteDefect(value,old!=null,workerIds.drop(1))};true}
        }
    }

    private fun siteDefectPhotoList(row:SiteDefect) {
        val photos=siteDefectPhotos.filter{it.defectId==row.id}
        val add=photos.size<SiteDefectRules.MAX_PHOTOS
        val choices=(if(add)listOf(t(33))else emptyList())+
            photos.mapIndexed{i,photo->t(32)+" "+(i+1)+" · "+photo.createdAt.take(10)}
        workDialog().setTitle(t(32)).setItems(choices.toTypedArray()){_,i->
            if(add && i==0){pendingSiteDefect=row.id;choosePhotoSource(PhotoCapture.DEFECT)}
            else showSiteDefectPhoto(photos[i-if(add)1 else 0])
        }.setNegativeButton(t(14),null).show()
    }

    private fun showSiteDefectPhoto(info:SiteDefectPhotoInfo) {
        busy=true
        worker.execute{
            val result=runCatching {
                val bytes=requireNotNull(dao.siteDefectPhoto(info.id,info.defectId))
                requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
            }
            runOnUiThread{
                busy=false
                if(isDestroyed || isFinishing){result.getOrNull()?.recycle();return@runOnUiThread}
                result.onSuccess{bitmap->
                    val img=ImageView(this).apply{
                        setImageBitmap(bitmap);adjustViewBounds=true;maxHeight=dp(480);contentDescription=t(32)
                    }
                    val dlg=workDialog().setTitle(t(32)).setView(img).setNegativeButton(t(14),null)
                        .setNeutralButton(t(34)){_,_->
                            workDialog().setMessage(t(35)).setNegativeButton(t(14),null).setPositiveButton(t(34)){_,_->
                                refresh{check(dao.deleteSiteDefectPhoto(info.id,info.defectId)==1)}
                            }.show()
                        }.create()
                    dlg.setOnDismissListener{img.setImageDrawable(null);bitmap.recycle()};dlg.show()
                }.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun handoverScreen() {
        body.addView(label(t(207),22f))
        val h=handovers.find{it.id==selectedHandoverId}
        if(h==null) {
            body.addView(addEntryButton(t(208)){handoverDialog(null)})
            body.addView(button(projects.find{it.id==handoverProjectId}?.name ?: t(31)){
                workDialog().setTitle(t(1)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()){_,i->handoverProjectId=projects.getOrNull(i-1)?.id;render()}.show()
            })
            val shown=handovers.filter{handoverProjectId==null || it.projectId==handoverProjectId}
            if(shown.isEmpty()) body.addView(label(t(15)))
            for(v in shown){
                card(v.title,listOf(projects.find{it.id==v.projectId}?.name.orEmpty(),v.date,t(210+HandoverRules.decisions.indexOf(v.decision)),t(189)+": "+handoverDefects.count{it.handoverId==v.id && it.closedDate==null}).joinToString("\n")){selectedHandoverId=v.id;render()}
                body.addView(pdfAction(){exportHandover(v,handoverDefects.filter{it.handoverId==v.id})})
            }
            return
        }
        body.addView(button("‹ "+t(207)){selectedHandoverId=null;render()})
        body.addView(label(h.title,20f));body.addView(label(h.date+" · "+t(210+HandoverRules.decisions.indexOf(h.decision))))
        body.addView(label(h.participants));body.addView(label(h.scope));body.addView(label(h.notes))
        h.decisionDate?.let{body.addView(label(t(120)+": "+it+" · "+h.decidedBy+" · "+h.decisionReference));body.addView(label(t(127),14f))}
        val rows=handoverDefects.filter{it.handoverId==h.id}
        if(h.decision=="draft") {
            body.addView(editEntryButton(t(208)){handoverDialog(h)})
            body.addView(addEntryButton(t(209)){handoverDefectDialog(h,null)})
        }
        body.addView(pdfAction(){exportHandover(h,rows)})
        body.addView(label(t(189)+" ("+rows.count{it.closedDate==null}+")",20f))
        for(v in rows) {
            card(v.description,listOf(v.location,v.action,v.responsible,v.dueDate.orEmpty(),if(HandoverRules.overdue(v,LocalDate.now()))t(74) else "",v.closedDate?.let{t(180)+": "+it} ?: t(182),v.verifiedBy,v.closureNote).filter{it.isNotBlank()}.joinToString("\n")){
                if(h.decision=="draft" || v.closedDate==null) handoverDefectDialog(h,v)
                else workDialog().setTitle(v.description).setMessage(v.verifiedBy+"\n"+v.closureNote).setPositiveButton(t(14),null).show()
            }
            for(phase in listOf("before","after")){
                val count=handoverPhotos.count{it.defectId==v.id && it.phase==phase}
                if(count>0 || HandoverEvidence.editable(h,v,phase))
                    body.addView(button(t(if(phase=="before")186 else 187)+" ("+count+")"){handoverPhotoDialog(h,v,phase)})
            }
        }
    }
    private fun handoverPhotoDialog(h:Handover,d:HandoverDefect,phase:String) {
        val key=if(phase=="before")186 else 187
        val rows=handoverPhotos.filter{it.defectId==d.id && it.phase==phase}
        val canAdd=HandoverEvidence.editable(h,d,phase) && rows.size<20
        val choices=(if(canAdd)listOf(t(33))else emptyList())+rows.mapIndexed{i,p->t(key)+" "+(i+1)+" · "+p.createdAt.take(10)}
        if(choices.isEmpty())return
        workDialog().setTitle(t(key)).setItems(choices.toTypedArray()){_,index->
            if(canAdd && index==0){
                pendingHandoverDefect=d.id;pendingHandoverPhase=phase;choosePhotoSource(112)
            }else showHandoverPhoto(rows[index-if(canAdd)1 else 0],h,d)
        }.setNegativeButton(t(14),null).show()
    }
    private fun showHandoverPhoto(info:HandoverPhotoInfo,h:Handover,d:HandoverDefect) {
        busy=true
        worker.execute{
            val result=runCatching{PhotoMarkupRenderer.renderBitmap(dao,"handover",info.id)}
            runOnUiThread{
                busy=false
                if(isDestroyed || isFinishing){result.getOrNull()?.recycle();return@runOnUiThread}
                result.onSuccess{bitmap->
                    val img=ImageView(this).apply{setImageBitmap(bitmap);adjustViewBounds=true;maxHeight=dp(480);contentDescription=t(if(info.phase=="before")186 else 187)}
                    val builder=workDialog().setTitle(img.contentDescription).setView(img).setNegativeButton(t(14),null)
                    if(HandoverEvidence.editable(h,d,info.phase))builder.setPositiveButton(t(287)){_,_->editPhoto("handover",info.id)}
                    if(HandoverEvidence.editable(h,d,info.phase))builder.setNeutralButton(t(34)){_,_->
                        workDialog().setMessage(t(35)).setNegativeButton(t(14),null).setPositiveButton(t(34)){_,_->refresh{dao.removeHandoverPhoto(info.id,info.defectId)}}.show()
                    }
                    val dlg=builder.create();dlg.setOnDismissListener{img.setImageDrawable(null);bitmap.recycle()};dlg.show()
                }.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun handoverDialog(old:Handover?) {
        if(projects.isEmpty()){Toast.makeText(this,t(16),Toast.LENGTH_LONG).show();return}
        if(old!=null && old.decision!="draft") return
        val f=form();val p=spinner(f,1,projects.map{it.name+" · "+it.street},projects.indexOfFirst{it.id==(old?.projectId ?: handoverProjectId)})
        val title=field(f,7,old?.title.orEmpty());val date=dateField(f,12,old?.date ?: LocalDate.now().toString())
        if(old!=null){p.isEnabled=false;date.isEnabled=false}
        val people=field(f,174,old?.participants.orEmpty(),true);val scope=field(f,175,old?.scope.orEmpty(),true);val notes=field(f,20,old?.notes.orEmpty(),true)
        val allowed=if(old==null) listOf("draft") else HandoverRules.decisions
        val state=spinner(f,65,allowed.map{t(210+HandoverRules.decisions.indexOf(it))},0)
        val decisionDate=dateField(f,120,"",optional=true);val who=field(f,121,"");val ref=field(f,122,"",true)
        f.addView(label(t(216),14f))
        dialog(208,f,remove=old?.let{v->DeleteRecord(v.title){dao.deleteHandover(v.id)}}) {
            val st=allowed[state.selectedItemPosition]
            val v=(old ?: Handover(projectId=projects[p.selectedItemPosition].id,title="",date=date.text.toString().trim(),participants="",scope="")).copy(
                title=title.text.toString().trim(),participants=people.text.toString().trim(),scope=scope.text.toString().trim(),notes=notes.text.toString().trim(),decision=st,
                decisionDate=if(st=="draft")null else decisionDate.text.toString().trim().ifBlank{null},decidedBy=if(st=="draft")"" else who.text.toString().trim(),
                decisionReference=if(st=="draft")"" else ref.text.toString().trim(),modifiedAt=Instant.now().toString())
            if(!HandoverRules.valid(v) || !HandoverRules.transition(old,v,handoverDefects.filter{it.handoverId==v.id})) invalid()
            else {refresh{dao.saveHandover(v,old!=null)};true}
        }
    }
    private fun handoverDefectDialog(h:Handover,old:HandoverDefect?) {
        if(h.decision!="draft" && (old==null || old.closedDate!=null)) return
        val f=form();val loc=field(f,156,old?.location.orEmpty());val desc=field(f,176,old?.description.orEmpty(),true)
        val action=field(f,177,old?.action.orEmpty(),true);val responsible=field(f,30,old?.responsible.orEmpty());val due=dateField(f,178,old?.dueDate.orEmpty(),optional=true)
        if(h.decision!="draft") listOf(loc,desc,action,responsible,due).forEach{it.isEnabled=false}
        val closed=dateField(f,180,old?.closedDate.orEmpty(),optional=true);val verified=field(f,214,old?.verifiedBy.orEmpty());val closure=field(f,181,old?.closureNote.orEmpty(),true)
        dialog(209,f,remove=old?.takeIf{h.decision=="draft"}?.let{v->DeleteRecord(v.description,handoverPhotos.count{it.defectId==v.id}){dao.deleteHandoverDefectRecord(v.id)}}) {
            val v=(old ?: HandoverDefect(handoverId=h.id,location="",description="",action="",responsible="",dueDate=null)).copy(
                location=loc.text.toString().trim(),description=desc.text.toString().trim(),action=action.text.toString().trim(),responsible=responsible.text.toString().trim(),
                dueDate=due.text.toString().trim().ifBlank{null},closedDate=closed.text.toString().trim().ifBlank{null},verifiedBy=verified.text.toString().trim(),closureNote=closure.text.toString().trim(),modifiedAt=Instant.now().toString())
            if(!HandoverRules.validDefect(h,v) || !HandoverRules.defectTransition(h,old,v)) invalid()
            else {refresh{dao.saveHandoverDefect(v,old!=null)};true}
        }
    }
    private fun exportHandover(h:Handover,rows:List<HandoverDefect>) {
        withPdfLanguage{chosen->exportHandover(h,rows,chosen)}
    }
    private fun exportHandover(h:Handover,rows:List<HandoverDefect>,lang:String) {
        val project=projects.find{it.id==h.projectId} ?: return
        val client=clients.find{it.id==project.clientId}
        val file=File(cacheDir,"handover-"+java.util.UUID.randomUUID()+".pdf")
        val exportName = SiteExportName.create(project.name, Labels.text(lang,207), LocalDate.now())
        busy=true
        worker.execute {
            val result=runCatching{
                val images=HandoverEvidence.pages(rows,dao.handoverPhotos(),lang,{PhotoMarkupRenderer.hasMarks(dao,"handover",it)}){PhotoMarkupRenderer.renderBitmap(dao,"handover",it)}
                EstimatePdf.write(file,HandoverDocument.create(project,client,h,rows,lang),images,profile=PdfProfile.read(prefs,lang))
            }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing){file.delete();return@runOnUiThread}
                if(result.isSuccess) previewPdf(file,exportName=exportName) else {file.delete();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun warrantyScreen() {
        body.addView(label(t(217),22f))
        val w=warranties.find{it.id==selectedWarrantyId}
        if(w==null) {
            body.addView(addEntryButton(t(218)){warrantyDialog(null)})
            body.addView(button(projects.find{it.id==warrantyProjectId}?.name ?: t(31)){
                workDialog().setTitle(t(1)).setItems((listOf(t(31))+projects.map{it.name+" · "+it.street}).toTypedArray()){_,i->warrantyProjectId=projects.getOrNull(i-1)?.id;render()}.show()
            })
            val shown=warranties.filter{warrantyProjectId==null || it.projectId==warrantyProjectId}
            if(shown.isEmpty()) body.addView(label(t(15)))
            for(v in shown){
                card(v.title,listOf(projects.find{it.id==v.projectId}?.name.orEmpty(),v.provider,v.startDate+" — "+v.endDate,t(224+WarrantyRules.period(v,LocalDate.now())),t(189)+": "+warrantyEvents.count{it.warrantyId==v.id && it.closedDate==null}).joinToString("\n")){selectedWarrantyId=v.id;render()}
                body.addView(pdfAction(){exportWarranty(v,warrantyEvents.filter{it.warrantyId==v.id})})
            }
            return
        }
        body.addView(button("‹ "+t(217)){selectedWarrantyId=null;render()})
        body.addView(label(w.title,20f));body.addView(label(w.scope));body.addView(label(w.provider+" · "+w.reference))
        body.addView(label(w.startDate+" — "+w.endDate+" · "+t(224+WarrantyRules.period(w,LocalDate.now()))))
        body.addView(label(t(227),14f));body.addView(label(w.notes))
        body.addView(editEntryButton(t(218)){warrantyDialog(w)})
        body.addView(addEntryButton(t(219)){warrantyEventDialog(w,null)})
        val rows=warrantyEvents.filter{it.warrantyId==w.id}
        body.addView(pdfAction(){exportWarranty(w,rows)})
        for(v in rows) {
            card(v.description,listOf(t(220+WarrantyRules.kinds.indexOf(v.kind)),v.date,v.location,v.responsible,v.action,v.dueDate.orEmpty(),if(WarrantyRules.overdue(v,LocalDate.now()))t(74) else "",v.closedDate?.let{t(180)+": "+it} ?: t(182),v.verifiedBy,v.closureNote).filter{it.isNotBlank()}.joinToString("\n")){
                if(v.closedDate==null) warrantyEventDialog(w,v) else workDialog().setTitle(v.description).setMessage(v.verifiedBy+"\n"+v.closureNote).setPositiveButton(t(14),null).show()
            }
            for(phase in listOf("before","after")) {
                body.addView(button(t(if(phase=="before")186 else 187)+" ("+warrantyPhotos.count{it.eventId==v.id && it.phase==phase}+")"){warrantyPhotoDialog(v,phase)})
            }
        }
    }
    private fun warrantyDialog(old:Warranty?) {
        if(projects.isEmpty()){Toast.makeText(this,t(16),Toast.LENGTH_LONG).show();return}
        val f=form();val p=spinner(f,1,projects.map{it.name+" · "+it.street},projects.indexOfFirst{it.id==(old?.projectId ?: warrantyProjectId)})
        val title=field(f,7,old?.title.orEmpty());val scope=field(f,175,old?.scope.orEmpty(),true)
        val provider=field(f,222,old?.provider.orEmpty());val reference=field(f,122,old?.reference.orEmpty())
        val start=dateField(f,72,old?.startDate ?: LocalDate.now().toString());val end=dateField(f,73,old?.endDate.orEmpty());val notes=field(f,20,old?.notes.orEmpty(),true)
        if(old!=null) p.isEnabled=false
        if(old!=null && warrantyEvents.any{it.warrantyId==old.id}) listOf(scope,provider,reference,start,end).forEach{it.isEnabled=false}
        f.addView(label(t(227),14f))
        dialog(218,f,remove=old?.let{v->DeleteRecord(v.title){dao.deleteWarranty(v.id)}}) {
            val v=(old ?: Warranty(projectId=projects[p.selectedItemPosition].id,title="",scope="",provider="",reference="",startDate="",endDate="")).copy(
                title=title.text.toString().trim(),scope=scope.text.toString().trim(),provider=provider.text.toString().trim(),reference=reference.text.toString().trim(),
                startDate=start.text.toString().trim(),endDate=end.text.toString().trim(),notes=notes.text.toString().trim(),modifiedAt=Instant.now().toString())
            if(!WarrantyRules.valid(v)) invalid() else {refresh{dao.saveWarranty(v,old!=null)};true}
        }
    }
    private fun warrantyEventDialog(w:Warranty,old:WarrantyEvent?) {
        val f=form();val kind=spinner(f,65,WarrantyRules.kinds.indices.map{t(220+it)},WarrantyRules.kinds.indexOf(old?.kind ?: "claim"))
        val date=dateField(f,12,old?.date ?: LocalDate.now().toString());val location=field(f,156,old?.location.orEmpty())
        if(old!=null){kind.isEnabled=false;date.isEnabled=false}
        val desc=field(f,176,old?.description.orEmpty(),true);val person=field(f,30,old?.responsible.orEmpty());val action=field(f,177,old?.action.orEmpty(),true)
        val due=dateField(f,178,old?.dueDate.orEmpty(),optional=true);val closed=dateField(f,180,old?.closedDate.orEmpty(),optional=true);val verified=field(f,214,old?.verifiedBy.orEmpty());val closure=field(f,181,old?.closureNote.orEmpty(),true)
        dialog(219,f,remove=old?.takeIf{it.closedDate==null}?.let{v->DeleteRecord(v.description,warrantyPhotos.count{it.eventId==v.id}){dao.deleteWarrantyEventRecord(v.id)}}) {
            val v=(old ?: WarrantyEvent(warrantyId=w.id,kind=WarrantyRules.kinds[kind.selectedItemPosition],date=date.text.toString().trim(),location="",description="",responsible="",action="",dueDate=null)).copy(
                location=location.text.toString().trim(),description=desc.text.toString().trim(),responsible=person.text.toString().trim(),action=action.text.toString().trim(),
                dueDate=due.text.toString().trim().ifBlank{null},closedDate=closed.text.toString().trim().ifBlank{null},verifiedBy=verified.text.toString().trim(),closureNote=closure.text.toString().trim(),modifiedAt=Instant.now().toString())
            if(!WarrantyRules.validEvent(w,v) || !WarrantyRules.transition(old,v)) invalid() else {refresh{dao.saveWarrantyEvent(v,old!=null)};true}
        }
    }
    private fun warrantyPhotoDialog(v:WarrantyEvent,phase:String) {
        val key=if(phase=="before")186 else 187
        val existing=warrantyPhotos.filter{it.eventId==v.id && it.phase==phase}
        workDialog().setTitle(t(key)).setItems((listOf(t(33))+existing.mapIndexed{i,p->t(key)+" "+(i+1)+" · "+p.createdAt.take(10)}).toTypedArray()){_,i->
            if(i==0) {
                if(existing.size>=20){Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return@setItems}
                pendingWarrantyEvent=v.id;pendingWarrantyPhase=phase
                choosePhotoSource(106)
            } else showWarrantyPhoto(existing[i-1])
        }.setNegativeButton(t(14),null).show()
    }
    private fun showWarrantyPhoto(info:WarrantyPhotoInfo) {
        busy=true
        worker.execute {
            val result=runCatching{PhotoMarkupRenderer.renderBitmap(dao,"warranty",info.id)}
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing){result.getOrNull()?.recycle();return@runOnUiThread}
                result.onSuccess{bitmap->
                    val img=ImageView(this).apply{setImageBitmap(bitmap);adjustViewBounds=true;contentDescription=t(if(info.phase=="before")186 else 187)}
                    val dlg=workDialog().setTitle(img.contentDescription).setView(img).setNegativeButton(t(14),null).setPositiveButton(t(287)){_,_->editPhoto("warranty",info.id)}.setNeutralButton(t(34)){_,_->
                        workDialog().setMessage(t(35)).setNegativeButton(t(14),null).setPositiveButton(t(34)){_,_->refresh{check(dao.deleteWarrantyPhoto(info.id,info.eventId)==1)}}.show()
                    }.create()
                    dlg.setOnDismissListener{img.setImageDrawable(null);bitmap.recycle()};dlg.show()
                }.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun exportWarranty(w:Warranty,rows:List<WarrantyEvent>) {
        withPdfLanguage{chosen->exportWarranty(w,rows,chosen)}
    }
    private fun exportWarranty(w:Warranty,rows:List<WarrantyEvent>,lang:String) {
        val project=projects.find{it.id==w.projectId} ?: return
        val file=File(cacheDir,"warranty-"+java.util.UUID.randomUUID()+".pdf")
        val exportName = SiteExportName.create(project.name, Labels.text(lang,217), LocalDate.now())
        busy=true
        worker.execute {
            val result=runCatching {
                val byId=rows.associateBy{it.id}
                val attached=dao.warrantyPhotos().filter{it.eventId in byId}.sortedWith(compareBy<WarrantyPhotoInfo>{it.eventId}.thenBy{if(it.phase=="before")0 else 1}.thenBy{it.createdAt})
                val images=attached.map{photo->val event=byId.getValue(photo.eventId);EstimatePdf.PhotoPage(Labels.text(lang,if(photo.phase=="before")186 else 187)+" · "+event.location+" · "+event.description.take(300)+" · "+photo.createdAt.take(10)+" · "+event.id,PhotoMarkupRenderer.hasMarks(dao,"warranty",photo.id)){PhotoMarkupRenderer.renderBitmap(dao,"warranty",photo.id)}}
                EstimatePdf.write(file,WarrantyDocument.create(project,w,rows,lang),images,profile=PdfProfile.read(prefs,lang))
            }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing){file.delete();return@runOnUiThread}
                if(result.isSuccess)previewPdf(file,exportName=exportName) else {file.delete();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun bundleScreen() {
        body.addView(label(t(228),22f))
        val project=projects.find{it.id==bundleProjectId}
        body.addView(button(project?.name ?: t(1)){
            workDialog().setTitle(t(1)).setItems(projects.map{it.name+" · "+it.street}.toTypedArray()){_,i->
                bundleProjectId=projects[i].id;bundleSelection.clear();render()
            }.show()
        })
        if(project==null){body.addView(label(t(16)));return}
        body.addView(button(t(if(bundleInternal)230 else 229)){
            workDialog().setTitle(t(228)).setItems(arrayOf(t(229),t(230))){_,i->
                bundleInternal=i==1;bundleSelection.clear();render()
            }.show()
        })
        body.addView(label(t(231),14f))
        val snapshot=SiteSnapshot(clients,projects,diary,photos,workers,shifts,tasks,taskDependencies,estimates,estimateLines,changes,financialEntries,receipts,safetyRounds,safetyCounts,safetyFindings,safetyPhotos,suppliers,purchases,purchaseDeliveries,handovers,handoverDefects,warranties,warrantyEvents,warrantyPhotos,handoverPhotos,checklistTemplates,checklistRuns,stockMoves)
        val catalog=BundleCatalog.create(snapshot,project,bundleInternal,language)
        val keys=catalog.map{it.key}.toSet()
        bundleSelection.retainAll(keys)
        body.addView(button(t(232)){bundleSelection.addAll(keys);render()})
        body.addView(button(t(235)){bundleSelection.clear();render()})
        if(catalog.isEmpty())body.addView(label(t(15)))
        for(item in catalog) body.addView(checkBox().apply{
            text=item.title;isChecked=item.key in bundleSelection
            setOnCheckedChangeListener{_,checked->if(checked)bundleSelection.add(item.key) else bundleSelection.remove(item.key)}
        })
        body.addView(button(t(233)){
            val chosen=bundleSelection.toSet()
            if(chosen.isEmpty() || chosen.size>200){invalid();return@button}
            val internal=bundleInternal
            workDialog().setTitle(t(233)).setMessage(t(231)+"\n"+t(if(internal)230 else 229)+" · "+chosen.size)
                .setNegativeButton(t(14),null).setPositiveButton(t(13)){_,_->exportBundle(project.id,internal,chosen)}.show()
        })
    }
    private fun exportBundle(projectId:String,internal:Boolean,selected:Set<String>) {
        withPdfLanguage{chosen->exportBundle(projectId,internal,selected,chosen)}
    }
    private fun exportBundle(projectId:String,internal:Boolean,selected:Set<String>,lang:String) {
        val file=File(cacheDir,"bundle-"+java.util.UUID.randomUUID()+".zip")
        val exportName = SiteExportName.create(projects.find { it.id==projectId }?.name, Labels.text(lang,228), LocalDate.now(), "zip")
        busy=true
        worker.execute {
            val result=runCatching {
                val snapshot=SiteSnapshot.read(dao)
                val project=requireNotNull(snapshot.projects.find{it.id==projectId})
                BundleExporter.write(file,snapshot,project,internal,selected,lang,dao,PdfProfile.read(prefs,lang))
            }
            runOnUiThread {
                busy=false
                if(isDestroyed || isFinishing){file.delete();return@runOnUiThread}
                if(result.isSuccess)reopenExport(file,exportName) else {file.delete();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun defaultCurrency()=EstimateMath.defaultCurrency(prefs.getString("default_currency",null))
    private fun currencyLabel(code:String):String {
        val locale=java.util.Locale.forLanguageTag(language)
        val name=runCatching{java.util.Currency.getInstance(code).getDisplayName(locale)}.getOrDefault(code)
        return if(name==code)code else "$code · $name"
    }
    private fun chooseDefaultCurrency(){
        val codes=EstimateMath.currencies
        workDialog().setTitle(t(106))
            .setSingleChoiceItems(codes.map(::currencyLabel).toTypedArray(),codes.indexOf(defaultCurrency())){d,index->
                val selected=codes[index]
                if(prefs.edit().putString("default_currency",selected).commit()){
                    financeCurrency=selected;financeEstimateId=null;d.dismiss();render()
                }else Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
            }.setNegativeButton(t(14),null).show()
    }
    private fun defaultDocumentLanguage()=SiteProfile.documentLanguage(prefs.getString("document_language",null),language)
    /** Capture the profile PDF locale once at export acceptance, not while the worker is writing. */
    private inline fun withPdfLanguage(generate:(String)->Unit){
        if(!busy && !isDestroyed && !isFinishing && !interceptOfflineWork())generate(defaultDocumentLanguage())
    }
    private fun chooseSpreadsheetLanguage(generate:(String)->Unit){
        if(busy || interceptOfflineWork())return
        val codes=Labels.names.keys.toList()
        var selected=codes.indexOf(defaultDocumentLanguage()).coerceAtLeast(0)
        workDialog().setTitle(t(331)+" · XLSX")
            .setSingleChoiceItems(codes.map{Labels.names.getValue(it)}.toTypedArray(),selected){_,i->selected=i}
            .setNegativeButton(t(14),null)
            .setPositiveButton(t(151)){_,_->if(!busy && !isDestroyed && !isFinishing)generate(codes[selected])}
            .show()
    }
    private fun reviewEntry():Button=Button(this).apply{
        text=SiteReviewLabels.get(language).title
        tag="site-review-entry"
        SiteSuiteStyle.button(this)
        // The isolated workspace need not wait for an ordinary startup database refresh.
        setOnClickListener {
            if(!locked() && SiteReviewAccess.enabled())startActivity(SiteReviewAccess.intent(this@MainActivity,language))
        }
    }

    private fun settings() {
        if(personalSettingsOpen){personalSettingsEditor();return}
        if(pdfLayoutOpen){pdfLayoutEditor();return}
        if(premiumPageOpen){premiumPage();return}
        body.addView(label(t(3),22f))
        if(SiteReviewAccess.enabled())body.addView(reviewEntry())
        body.addView(outlineButton(SiteGuideLabels.reminder(language).open,R.drawable.ic_suite_guide,::openSiteGuide))
        personalSettings()
        body.addView(outlineButton(PdfLayoutLabels.get(language,0),R.drawable.ic_suite_pdf){pdfLayoutOpen=true;render()})
        biometricSettings()
        if(premium.enabled){
            val row=outlineButton("Premium",R.drawable.ic_suite_backup){premiumPageOpen=true;render();refreshPremium()}
            paidPremiumRow=row
            refreshPaidPremiumBadge()
            body.addView(row)
        }
        privateBackupSettings()
        driveWorkspaceSettings()
        if(premium.enabled && ads.privacyRequired())body.addView(button(t(364)){ads.privacy{render()}})
        body.addView(label("VLADI Mobile Tools & Vision · vladi.fi",14f).apply {
            tag="settings-vladi-website"
            minimumHeight=dp(48)
            gravity=android.view.Gravity.CENTER_VERTICAL
            paintFlags=paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            isFocusable=true
            val ripple=android.util.TypedValue()
            if(theme.resolveAttribute(android.R.attr.selectableItemBackground,ripple,true)){
                setBackgroundResource(ripple.resourceId)
            }
            setOnClickListener {
                if(!busy)safeOfflineIntent(Intent(Intent.ACTION_VIEW,Uri.parse("https://vladi.fi/")))
            }
        },LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(8)})
    }
    private fun pdfPhotoQualitySettings(panel:LinearLayout) {
        val labels=PdfQualityLabels.get(language)
        val selected=PdfPhotoQuality.read(prefs.getString(PdfPhotoQuality.PREFERENCE,null))
        panel.addView(label(labels.title,20f))
        panel.addView(button(if(selected==PdfPhotoQuality.HIGH) labels.high else labels.ordinary) {
            workDialog().setTitle(labels.title)
                .setSingleChoiceItems(arrayOf(labels.ordinary,labels.high),selected.ordinal){dialog,index->
                    prefs.edit().putString(PdfPhotoQuality.PREFERENCE,PdfPhotoQuality.entries[index].name).apply()
                    dialog.dismiss();render()
                }.setNegativeButton(t(14),null).show()
        })
    }
    private fun driveWorkspaceSettings(){
        val connected=workspaceFolder()!=null
        body.addView(label("Google Drive",20f))
        body.addView(label(t(245)+": "+t(if(connected)247 else 246)))
        if(!sharedWorkspaceAllowed()){
            body.addView(label(t(365),14f))
            return
        }
        body.addView(outlineButton(SiteSharedPdfLabels.choose(language),R.drawable.ic_suite_drive,::pickSharedFolder))
        body.addView(outlineButton(CommonDrivePdf.openLabel(language),R.drawable.ic_suite_folder){
            workspaceFolder()?.let{browseDrivePdfFolder(it)}
        }.apply{isEnabled=connected})
    }
    private fun pdfLanguageTitle()=t(22)+" (PDF)"
    private fun personalSettings(){
        val panel=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;setPanel(this)
            setPadding(dp(12),dp(10),dp(12),dp(10))
        }
        panel.addView(label(t(320),20f).apply{setTypeface(null,Typeface.BOLD)})
        panel.addView(editEntryButton(t(323)){personalSettingsOpen=true;render()})
        body.addView(panel,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})
    }
    private fun closeSettingsSubpage(){
        personalSettingsOpen=false
        pdfLayoutOpen=false
        premiumPageOpen=false
        render()
    }

    private fun personalSettingsEditor(){
        val first=prefs.getString("profile_first_name","").orEmpty()
        val last=prefs.getString("profile_last_name","").orEmpty()
        val panel=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;setPanel(this)
            setPadding(dp(12),dp(10),dp(12),dp(10))
        }
        val heading=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            gravity=android.view.Gravity.CENTER_VERTICAL
        }
        heading.addView(button("‹",::closeSettingsSubpage).apply{
            contentDescription=t(3)
            textSize=26f
            minWidth=0
            minimumWidth=0
            setPadding(0,0,0,0)
        },LinearLayout.LayoutParams(dp(48),dp(48)))
        heading.addView(label(t(320),20f).apply{setTypeface(null,Typeface.BOLD)},LinearLayout.LayoutParams(0,-2,1f))
        panel.addView(heading)
        panel.addView(editEntryButton(t(321)+": "+first.ifBlank{"—"}){editPersonalSettings()})
        panel.addView(editEntryButton(t(322)+": "+last.ifBlank{"—"}){editPersonalSettings()})
        panel.addView(editEntryButton(ContactLabels.phone(language)+": "+prefs.getString("profile_phone","").orEmpty().ifBlank{"—"}){editPersonalSettings()})
        panel.addView(editEntryButton(ContactLabels.email(language)+": "+prefs.getString("profile_email","").orEmpty().ifBlank{"—"}){editPersonalSettings()})
        panel.addView(editEntryButton(t(21)+" · "+Labels.names.getValue(language)){chooseLanguage("ui_language",21)})
        panel.addView(fieldLabel(t(106)))
        panel.addView(editEntryButton(currencyLabel(defaultCurrency())){chooseDefaultCurrency()})
        pdfProfileSettings(panel)
        body.addView(panel,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})
    }
    private fun pdfProfileSettings(panel:LinearLayout){
        fun saved(key:String)=prefs.getString(PdfProfile.PREFIX+key,"").orEmpty()
        for((key,k) in listOf("position" to 333,"header" to 336,"footer" to 337)){
            panel.addView(label(t(k)+": "+saved(key).ifBlank{"—"}))
        }
        for((key,index) in listOf("company" to 1,"registration" to 2,"legal_address" to 3)){
            panel.addView(label(PdfLayoutLabels.get(language,index)+": "+saved(key).ifBlank{"—"}))
        }
        panel.addView(editEntryButton(t(323)){editPdfText()})
        for((key,k,request) in listOf(Triple("logo",335,1901),Triple("signature",334,1902))){
            panel.addView(fieldLabel(t(k)))
            ProfileImages.preview(saved(key))?.let{bitmap->
                panel.addView(ImageView(this).apply{setImageBitmap(bitmap);scaleType=ImageView.ScaleType.FIT_CENTER;contentDescription=t(k)},LinearLayout.LayoutParams(-1,dp(100)))
            }
            panel.addView(button(t(285)){pickGallery(request)})
            panel.addView(button(t(339)){pickImageFiles(request)})
            if(key=="signature")panel.addView(button(t(340)){drawProfileSignature()})
            if(saved(key).isNotBlank())panel.addView(button(t(34)){
                if(prefs.edit().remove(PdfProfile.PREFIX+key).putBoolean(PdfProfile.PREFIX+"show_"+key,false).commit())render()
                else Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
            })
        }
        panel.addView(label(t(341),14f))
    }
    private fun profileVisibility(panel:LinearLayout,key:String,labelKey:Int)=profileVisibility(panel,key,t(labelKey))
    private fun profileVisibility(panel:LinearLayout,key:String,caption:String){
        panel.addView(checkBox().apply{
            text=t(338)+" · "+caption
            isChecked=PdfProfile.enabled(prefs,key)
            setOnCheckedChangeListener{_,checked->
                if(!prefs.edit().putBoolean(PdfProfile.PREFIX+"show_"+key,checked).commit()){
                    Toast.makeText(this@MainActivity,t(18),Toast.LENGTH_LONG).show()
                    render()
                }
            }
        })
    }
    private fun editPdfText(){
        val f=form()
        val keys=listOf(Triple("position",t(333),100),Triple("company",PdfLayoutLabels.get(language,1),160),
            Triple("registration",PdfLayoutLabels.get(language,2),80),Triple("legal_address",PdfLayoutLabels.get(language,3),300),
            Triple("header",t(336),240),Triple("footer",t(337),240))
        val fields=keys.map{(key,caption,limit)->field(f,caption,prefs.getString(PdfProfile.PREFIX+key,"").orEmpty(),
            key in listOf("header","footer","legal_address")).apply{filters=arrayOf(android.text.InputFilter.LengthFilter(limit))}}
        dialog(332,f){
            val values=fields.map{it.text.toString().trim()}
            if(keys.zip(values).any{(k,v)->v.any{it.isISOControl() && !(it=='\n' && k.first in listOf("header","footer","legal_address"))}})invalid()
            else {
                val editor=prefs.edit()
                keys.zip(values).forEach{(key,value)->editor.putString(PdfProfile.PREFIX+key.first,value)}
                if(editor.commit()){render();true}else{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();false}
            }
        }
    }
    private fun pdfLayoutEditor(){
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPanel(this);setPadding(dp(12),dp(10),dp(12),dp(10))}
        val heading=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL}
        heading.addView(button("‹",::closeSettingsSubpage).apply{contentDescription=t(3);textSize=26f;minWidth=0;minimumWidth=0},LinearLayout.LayoutParams(dp(48),dp(48)))
        heading.addView(label(PdfLayoutLabels.get(language,0),20f).apply{setTypeface(null,Typeface.BOLD)},LinearLayout.LayoutParams(0,-2,1f))
        panel.addView(heading)
        fun text(i:Int)=PdfLayoutLabels.get(language,i)
        val fields=mapOf("first_name" to t(321),"last_name" to t(322),"phone" to ContactLabels.phone(language),
            "email" to ContactLabels.email(language),"position" to t(333),"company" to text(1),"registration" to text(2),
            "legal_address" to text(3),"ui_language" to t(21),"logo" to t(335),"header" to t(336),"footer" to t(337),"signature" to t(334))
        val left=prefs.getString(PdfProfile.PREFIX+"logo_side","right")=="left"
        fun choice(target:LinearLayout,caption:String,pref:String,values:List<String>,captions:List<String>,initial:String){
            target.addView(button(caption){
                workDialog().setTitle(caption).setSingleChoiceItems(captions.toTypedArray(),values.indexOf(initial).coerceAtLeast(0)){dlg,index->
                    if(prefs.edit().putString(pref,values[index]).commit()){dlg.dismiss();render()}
                    else Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
                }.setNegativeButton(t(14),null).show()
            })
        }
        for(key in PdfLayoutOptions.fields){
            val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;background=background(Color.rgb(245,248,246));setPadding(dp(8),dp(4),dp(8),dp(6))}
            profileVisibility(row,key,fields.getValue(key))
            val place=PdfLayoutOptions.read(key,left){k,d->prefs.getString(k,d) ?: d}
            val prefix=PdfProfile.PREFIX+"place_"+key+"_"
            val stack=resources.configuration.fontScale>=1.3f || resources.configuration.screenWidthDp<360
            val positions=LinearLayout(this).apply{orientation=if(stack)LinearLayout.VERTICAL else LinearLayout.HORIZONTAL}
            fun axis(values:List<String>,captions:List<String>,pref:String,initial:String){
                val cell=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
                choice(cell,captions[values.indexOf(initial)],prefix+pref,values,captions,initial)
                positions.addView(cell,if(stack)LinearLayout.LayoutParams(-1,-2) else LinearLayout.LayoutParams(0,-2,1f))
            }
            axis(listOf("left","right"),listOf(text(4),text(5)),"side",if(place.right)"right" else "left")
            axis(listOf("top","bottom"),listOf(text(6),text(7)),"vertical",if(place.bottom)"bottom" else "top")
            row.addView(positions)
            val pages=listOf("first","last","all","ends");val captions=listOf(text(8),text(9),text(10),text(12))
            choice(row,captions[pages.indexOf(place.pages)],prefix+"pages",pages,captions,place.pages)
            panel.addView(row,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(6)})
        }
        panel.addView(label(text(11),18f))
        val counts=PdfLayoutOptions.counts.map{it.toString()}
        val count=PdfLayoutOptions.count(prefs.getString(PdfLayoutOptions.COUNT,null)).toString()
        choice(panel,count,PdfLayoutOptions.COUNT,counts,counts,count)
        pdfPhotoQualitySettings(panel)
        panel.addView(editEntryButton(pdfLanguageTitle()+" · "+Labels.names.getValue(defaultDocumentLanguage())){chooseLanguage("document_language",22)})
        body.addView(panel)
    }
    private fun saveProfileImage(key:String,uri:Uri){
        busy=true
        worker.execute{
            val result=runCatching{check(prefs.edit().putString(PdfProfile.PREFIX+key,ProfileImages.read(this,uri)).commit())}
            runOnUiThread{
                busy=false
                if(isDestroyed || isFinishing)return@runOnUiThread
                if(result.isSuccess)render() else Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
            }
        }
    }
    private fun drawProfileSignature(){
        val f=form()
        val pad=ProfileSignatureView(this)
        f.addView(pad,LinearLayout.LayoutParams(-1,dp(180)))
        f.addView(button(t(235)){pad.clear()})
        dialog(334,f){
            if(!pad.hasInk){invalid();false}
            else if(runCatching{prefs.edit().putString(PdfProfile.PREFIX+"signature",pad.encoded()).commit()}.getOrDefault(false)){render();true}
            else{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();false}
        }
    }
    private fun editPersonalSettings(){
        val f=form()
        val first=field(f,321,prefs.getString("profile_first_name","").orEmpty())
        val last=field(f,322,prefs.getString("profile_last_name","").orEmpty())
        listOf(first,last).forEach{it.inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS or android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME
            it.filters=arrayOf(android.text.InputFilter.LengthFilter(100));it.setSingleLine(true)}
        val phone=field(f,ContactLabels.phone(language),prefs.getString("profile_phone","").orEmpty()).apply{
            inputType=android.text.InputType.TYPE_CLASS_PHONE;filters=arrayOf(android.text.InputFilter.LengthFilter(64));setSingleLine(true)
        }
        val email=field(f,357,prefs.getString("profile_email","").orEmpty()).apply{
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            filters=arrayOf(android.text.InputFilter.LengthFilter(254));setSingleLine(true)
        }
        val d=workDialog().setTitle(t(320)).setView(ScrollView(this).apply{addView(f)})
            .setNegativeButton(t(14),null).setPositiveButton(t(13),null).create()
        d.setOnShowListener{
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val a=first.text.toString().trim();val b=last.text.toString().trim()
                val tel=phone.text.toString().trim();val mail=email.text.toString().trim()
                if(!SiteProfile.validName(a)||!SiteProfile.validName(b)||!SiteProfile.validPhone(tel)||!SiteProfile.validEmail(mail)){invalid();return@setOnClickListener}
                if(!prefs.edit().putString("profile_first_name",a).putString("profile_last_name",b)
                    .putString("profile_phone",tel).putString("profile_email",mail).commit()){
                    Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return@setOnClickListener
                }
                d.dismiss();render()
            }
        }
        d.show()
    }
    private fun trialAvailable() = !premium.developerFree() && GuestTrial.offered(premium.enabled,
        premium.checkoutEnabled, BuildConfig.SITE_DEVELOPER_TEST || BuildConfig.SITE_TRIAL_UI_TEST)
    private fun trialEnded() = trialAvailable() && guestTrial?.remaining == 0L && !premium.offlinePremium()
    private fun startSiteTrial(){
        if(!trialAvailable() || premium.offlinePremium() || !guestTrialStore.start()){
            Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return
        }
        updateGuestTrial(refreshUi=false);showOrHideOfflineGate();render()
    }
    private fun siteAdsAllowed() = BuildConfig.SITE_ADS_ENABLED && premium.enabled && internet.online &&
        premium.adsAllowed() && !activeGuestTrialNow()
    private fun mayShowReportInterstitial() = BuildConfig.SITE_PRODUCTION_ADS && !BuildConfig.DEBUG &&
        !BuildConfig.SITE_DEVELOPER_TEST && !BuildConfig.SITE_TRIAL_UI_TEST && premiumForeground &&
        !isDestroyed && !isFinishing && !locked() && !welcomeVisible && !guideVisible && !busy &&
        siteAdsAllowed() && internet.validated()
    private fun cancelReportInterstitial() {
        reportInterstitial.clear()
        if(adsDelegate.isInitialized()) ads.clearReportInterstitial()
    }
    private fun updateGuestTrial(refreshUi: Boolean = true) {
        premiumHandler.removeCallbacks(trialTick)
        if (!trialAvailable()) return
        val wasActive = (guestTrial?.remaining ?: 0L) > 0L
        guestTrial = guestTrialStore.current()
        val remaining = guestTrial?.remaining ?: 0L
        showOrHideOfflineGate()
        if (premiumForeground && remaining > 0L) premiumHandler.postDelayed(trialTick, remaining.coerceAtMost(60000L))
        if (!refreshUi || wasActive == (remaining > 0L) || !::root.isInitialized || welcomeVisible || isDestroyed || isFinishing) return
        if (!busy && (screen == SiteNavigation.HOME || (screen == 3 && !personalSettingsOpen && !pdfLayoutOpen))) render()
        else if (screen != 3) ads.attach(root, siteAdsAllowed())
    }
    private fun addTrialOffer() {
        val copy = GuestTrialLabels.get(language)
        val current = guestTrial
        when {
            current == null -> {
                body.addView(label(copy.scope,14f))
                body.addView(button(copy.start,::startSiteTrial))
            }
            current.remaining > 0L -> body.addView(label(copy.active,14f))
            !current.dismissed -> addTrialEndedActions(onPremiumPage = true)
        }
    }
    private fun addTrialEndedActions(onPremiumPage: Boolean = false) {
        val copy = GuestTrialLabels.get(language)
        body.addView(label(copy.ended,14f))
        if (premium.checkoutEnabled && !onPremiumPage) body.addView(button(t(354)){
            navigate(3); premiumPageOpen=true; render(); refreshPremium()
        })
        body.addView(button(copy.continueFree){
            if (guestTrialStore.dismiss()) {
                guestTrial = guestTrialStore.current()
                if (onPremiumPage) navigate(SiteNavigation.HOME) else render()
            } else Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
        })
    }
    private fun activeGuestTrialNow(): Boolean =
        // The record is loaded or created only when trialAvailable(); QA Free can still override it.
        premium.enabled && !premium.developerFree() && guestTrialStore.activeNow(guestTrial)

    // Check at use time, not just when the settings view or document picker opened.
    private fun sharedWorkspaceAllowed():Boolean = GuestTrial.driveAllowed(
        premium.enabled, internet.validated(), premium.premium(), activeGuestTrialNow()
    )
    // Operation marker only. Android's persisted SAF grant, not any app identity,
    // determines which folder may be used. Do not silently adopt previously account-bound folders.
    private fun driveAuthorization():String? = if(sharedWorkspaceAllowed()) "site-saf-v1" else null
    private fun workspaceFolder():String? {
        val authorization=driveAuthorization() ?: return null
        return prefs.getString("site_play_shared_tree",null)?.takeIf{
            authorization==prefs.getString("tep_tree_authorization",null) &&
                !WorkspaceAccess.overlap(it,prefs.getString("site_play_private_tree",null)) &&
                WorkspaceAccess.persistedForSharedRead(contentResolver,Uri.parse(it))
        }
    }
    private fun refreshPremium(){
        if(premium.enabled && premium.checkoutEnabled && internet.online) premium.refresh()
    }
    private fun refreshPaidPremiumBadge(){
        val row=paidPremiumRow ?: return
        val tint=SitePaidPremiumBadge.tint(premium.verifiedPaidForBadge())
        if(row.compoundDrawableTintList?.defaultColor==tint)return
        row.compoundDrawableTintList=android.content.res.ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),
            intArrayOf(SiteSuiteStyle.DISABLED_INK,tint))
    }
    private fun onPremiumChanged(){
        refreshPaidPremiumBadge()
        showOrHideOfflineGate()
        if(!isDestroyed && !isFinishing && !busy && ::root.isInitialized && !welcomeVisible){
            if(screen==3 && !personalSettingsOpen && !pdfLayoutOpen)render()
            else if(screen!=3)ads.attach(root,siteAdsAllowed())
        }
    }
    private fun premiumPage(){
        body.addView(button("‹ "+t(3)){premiumPageOpen=false;render()})
        body.addView(label("Premium",24f).apply{setTypeface(null,Typeface.BOLD)})
        if(trialAvailable() && !premium.offlinePremium())addTrialOffer()
        body.addView(label(if(hasSiteOfflineEntitlement())"Premium" else t(366),18f))
        body.addView(label(premiumTerms(language),14f))
        body.addView(label(SiteSharedPdfLabels.hint(language),14f))
        body.addView(label(SiteOfflineLabels.get(language).benefit,14f))
        body.addView(label(SiteOfflineLabels.get(language).note,14f))
        body.addView(label(t(365),14f))
        if(premium.checkoutEnabled){
            premium.price?.let{body.addView(label(it,20f))}
            if(premium.pending)body.addView(label(t(367)))
            if(!premium.offlinePremium() && !premium.canManage && !premium.pending){
                body.addView(actionButton(t(354),SiteSuiteStyle.Action.PRIMARY){premium.buy()}.apply{isEnabled=premium.purchaseReady})
            }
            body.addView(button(t(355)){refreshPremium()}.apply{isEnabled=internet.online})
            body.addView(button(SiteOfflineLabels.get(language).subscription){safeOfflineIntent(premium.manage())})
        }else body.addView(label(t(363),14f))
        if(BuildConfig.SITE_DEVELOPER_TEST){
            val active=!premium.developerFree()
            body.addView(label(t(316)+": "+t(if(active)317 else 318)))
            body.addView(button(t(if(active)318 else 317)){
                if(premium.setDeveloperFree(active)){
                    updateGuestTrial(refreshUi=false)
                    showOrHideOfflineGate()
                    render()
                }else Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
            })
        }
        body.addView(button(t(270)){navigate(SiteNavigation.HOME)})
        if(ads.privacyRequired())body.addView(button(t(364)){ads.privacy{render()}})
    }
    private fun privateBackupFolder():String? =
        prefs.getString("site_play_private_tree",null)?.takeIf{
            premium.enabled && driveAuthorization()?.let{authorization->authorization==prefs.getString("private_backup_authorization",null)}==true &&
                !WorkspaceAccess.overlap(it,prefs.getString("site_play_shared_tree",null)) &&
                WorkspaceAccess.persisted(contentResolver,Uri.parse(it))
        }
    private fun hasLocalBackupPremium():Boolean =
        hasSiteOfflineEntitlement()
    private fun privateBackupSettings(){
        body.addView(label(SiteBackupLabels.title(language),20f))
        if(!hasLocalBackupPremium()){
            if(premium.enabled)body.addView(outlineButton("Premium",R.drawable.ic_suite_backup){
                premiumPageOpen=true;render();refreshPremium()
            })
            return
        }
        body.addView(outlineButton(t(263),R.drawable.ic_suite_backup){createSiteBackup()})
        body.addView(outlineButton(t(264),R.drawable.ic_suite_backup){
            workDialog().setTitle(t(264)).setMessage(t(266)).setNegativeButton(t(14),null).setPositiveButton(t(13)){_,_->
                if(!hasLocalBackupPremium())return@setPositiveButton
                try{startActivityForResult(SitePrivateBackupAccess.deviceRestoreIntent(),110)}
                catch(e:Exception){Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }.show()
        })
        if(!sharedWorkspaceAllowed())return
        body.addView(label(t(370),16f))
        body.addView(label(t(371),14f))
        val folder=privateBackupFolder()
        body.addView(label(t(if(folder==null)246 else 247)))
        if(folder==null && prefs.getString("site_play_private_tree",null)!=null)body.addView(label(t(18),14f))
        val drive=DriveWorkspaceLabels.get(language)
        body.addView(button(if(folder==null)drive.chooseFolder else drive.changeFolder){
            val authorization=privateBackupDriveAuthorization() ?: return@button
            pendingPrivateBackupAuthorization=authorization
            try{startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply{
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
            },WorkspaceAccess.PRIVATE_BACKUP_REQUEST)}catch(e:Exception){
                pendingPrivateBackupAuthorization=null
                Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
            }
        })
        if(folder!=null){
            body.addView(button(t(372)){uploadPrivateBackup(folder)})
            body.addView(button(t(373)){browsePrivateBackups(folder)})
            body.addView(button(t(251)){
                workDialog().setTitle(t(251)).setNegativeButton(t(14),null).setPositiveButton(t(13)){_,_->
                    if(prefs.edit().remove("site_play_private_tree").remove("private_backup_authorization").commit()){
                        if(folder!=prefs.getString("site_play_shared_tree",null))runCatching{contentResolver.releasePersistableUriPermission(Uri.parse(folder),Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)}
                        render()
                    }
                }.show()
            })
        }
    }
    private fun privateBackupDriveAuthorization():String? =
        driveAuthorization()

    private fun connectPrivateBackup(uri:Uri,flags:Int,authorization:String){
        if(privateBackupDriveAuthorization()!=authorization || busy){Toast.makeText(this,t(365),Toast.LENGTH_LONG).show();return}
        val grant=Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val previous=prefs.getString("site_play_private_tree",null)
        val shared=prefs.getString("site_play_shared_tree",null)
        if((flags and grant)!=grant || WorkspaceAccess.overlap(shared,uri.toString())){
            showPrivateBackupFolderFailure();return
        }
        busy=true
        worker.execute{
            val result=runCatching{
                check(privateBackupDriveAuthorization()==authorization)
                contentResolver.takePersistableUriPermission(uri,grant)
                try{
                    check(privateBackupDriveAuthorization()==authorization && WorkspaceAccess.persisted(contentResolver,uri))
                    check(!WorkspaceAccess.providerOverlap(contentResolver,uri.toString(),shared))
                    PrivateDriveBackup.validateSelection(SafWorkspace(contentResolver,uri))
                    check(privateBackupDriveAuthorization()==authorization)
                    check(prefs.edit().putString("site_play_private_tree",uri.toString()).putString("private_backup_authorization",authorization).commit())
                }catch(e:Throwable){
                    if(previous!=uri.toString())runCatching{contentResolver.releasePersistableUriPermission(uri,grant)}
                    throw e
                }
                if(previous!=null && previous!=uri.toString() && previous!=shared)
                    runCatching{contentResolver.releasePersistableUriPermission(Uri.parse(previous),grant)}
            }
            runOnUiThread{
                busy=false;if(isDestroyed || isFinishing)return@runOnUiThread
                render()
                if(result.isFailure)showPrivateBackupFolderFailure()
                else Toast.makeText(this,t(247),Toast.LENGTH_SHORT).show()
            }
        }
    }
    private fun showPrivateBackupFolderFailure(){
        workDialog().setTitle(t(370)).setMessage(t(18)+"\n\n"+t(371))
            .setPositiveButton(android.R.string.ok,null).show()
    }
    private fun uploadPrivateBackup(folder:String){
        val authorization=privateBackupDriveAuthorization() ?: return
        if(folder!=privateBackupFolder() || busy)return
        workDialog().setTitle(t(372)).setMessage(t(265))
            .setNegativeButton(t(14),null).setPositiveButton(t(372)){_,_->
                if(privateBackupDriveAuthorization()!=authorization || folder!=privateBackupFolder() || busy)return@setPositiveButton
                val settings=SiteBackup.Settings(language,defaultDocumentLanguage(),prefs.getBoolean("onboarding_complete",false),prefs.getString("tep_workspace",null),defaultCurrency())
                busy=true
                worker.execute{
                    val allowed={privateBackupDriveAuthorization()==authorization && folder==privateBackupFolder()}
                    val result=runCatching{
                        check(allowed())
                        check(!WorkspaceAccess.providerOverlap(contentResolver,folder,prefs.getString("site_play_shared_tree",null)))
                        val stage=kotlin.io.path.createTempDirectory(cacheDir.toPath(),"site-drive-backup-").toFile()
                        try{
                            val zip=File(stage,"data.zip")
                            SiteBackup.write(zip,SiteDatabase.get(this),filesDir,settings.copy(calendar=SiteCalendar.snapshot(this),profile=BackupProfile.snapshot(prefs)))
                            check(allowed())
                            PrivateDriveBackup.publish(SafWorkspace(contentResolver,Uri.parse(folder)),zip,cacheDir,allowed)
                        }finally{stage.deleteRecursively()}
                    }
                    runOnUiThread{
                        busy=false;if(isDestroyed || isFinishing)return@runOnUiThread
                        Toast.makeText(this,if(result.isSuccess)BackupLabels.saved(language) else t(18),Toast.LENGTH_LONG).show();render()
                    }
                }
            }.show()
    }
    private fun browsePrivateBackups(folder:String){
        val authorization=privateBackupDriveAuthorization() ?: return
        if(busy || folder!=privateBackupFolder())return
        fun allowed()=privateBackupDriveAuthorization()==authorization && folder==privateBackupFolder()
        busy=true
        worker.execute{
            val result=runCatching{
                check(allowed())
                PrivateDriveBackup.list(SafWorkspace(contentResolver,Uri.parse(folder))).also{check(allowed())}
            }
            runOnUiThread{
                busy=false;if(isDestroyed || isFinishing || !allowed())return@runOnUiThread
                result.onSuccess{rows->
                    if(rows.isEmpty()){Toast.makeText(this,t(15),Toast.LENGTH_LONG).show();return@onSuccess}
                    workDialog().setTitle(t(373)).setItems(rows.map{ref->
                        Instant.parse(ref.createdAt).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))+" · "+String.format(java.util.Locale.forLanguageTag(language),"%.1f MB",ref.bytes/1048576.0)+" · "+(if(ref.encrypted)".tsbackup" else ".zip")
                    }.toTypedArray()){_,index->
                        workDialog().setTitle(t(373)).setMessage(t(266))
                            .setNegativeButton(t(14),null).setPositiveButton(t(13)){_,_->
                                if(!allowed())return@setPositiveButton
                                val ref=rows[index]
                                if(ref.encrypted)legacyBackupPassword{password->restorePrivateBackup(folder,ref,password,authorization)}
                                else restorePrivateBackup(folder,ref,null,authorization)
                            }.show()
                    }.setNegativeButton(t(14),null).show()
                }.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun restorePrivateBackup(folder:String,ref:PrivateDriveBackup.Ref,password:CharArray?,authorization:String){
        if(privateBackupDriveAuthorization()!=authorization || folder!=privateBackupFolder() || busy || ref.encrypted!=(password!=null)){
            password?.fill(' ');return
        }
        busy=true
        worker.execute{
            val result=runCatching{
                val allowed={privateBackupDriveAuthorization()==authorization && folder==privateBackupFolder()}
                check(allowed())
                val stage=kotlin.io.path.createTempDirectory(cacheDir.toPath(),"site-drive-restore-").toFile()
                try{
                    val file=File(stage,ref.filename)
                    PrivateDriveBackup.fetch(SafWorkspace(contentResolver,Uri.parse(folder)),ref,file,allowed)
                    check(allowed())
                    val zip=if(password!=null)File(stage,"data.zip").also{BackupEncryption.decrypt(file,it,password)} else file
                    check(allowed())
                    zip.inputStream().use{restoreSiteBackupData(it)}
                }finally{stage.deleteRecursively()}
            }
            password?.fill(' ')
            runOnUiThread{completeSiteRestore(result)}
        }
    }
    /** Only older encrypted copies need a password. New backups are standard ZIP files. */
    private fun legacyBackupPassword(onCancel:()->Unit={},action:(CharArray)->Unit){
        val f=form()
        val field=field(f,358).apply{
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            filters=arrayOf(android.text.InputFilter.LengthFilter(1024))
            setSingleLine(true);isSaveEnabled=false
            importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
        }
        var accepted=false
        val dlg=workDialog().setTitle(t(264)).setView(f)
            .setNegativeButton(t(14),null).setPositiveButton(t(13),null).create()
        dlg.setOnDismissListener{
            field.text.clear()
            if(!accepted)onCancel()
        }
        dlg.setOnShowListener{
            dlg.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val pass=CharArray(field.text.length){field.text[it]}
                if(pass.size !in 1..1024){
                    pass.fill(' ');invalid();return@setOnClickListener
                }
                accepted=true;dlg.dismiss();action(pass)
            }
        }
        dlg.show()
    }

    private fun createSiteBackup() {
        if(busy || !hasLocalBackupPremium())return
        val settings=SiteBackup.Settings(language,defaultDocumentLanguage(),prefs.getBoolean("onboarding_complete",false),prefs.getString("tep_workspace",null),defaultCurrency())
        val file=File(cacheDir,"backup-"+java.util.UUID.randomUUID()+".zip")
        busy=true;worker.execute{
            val result=runCatching{
                check(hasLocalBackupPremium())
                SiteBackup.write(file,SiteDatabase.get(this),filesDir,settings.copy(calendar=SiteCalendar.snapshot(this),profile=BackupProfile.snapshot(prefs)))
            }
            runOnUiThread{
                busy=false;if(isDestroyed || isFinishing){file.delete();return@runOnUiThread}
                if(result.isSuccess)reopenExport(file) else {file.delete();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun restoreSiteBackupData(input:java.io.InputStream):Pair<SiteBackup.Settings,Boolean>{
        val restored=SiteBackup.restore(input,SiteDatabase.get(this),filesDir,cacheDir){settings->
            settings.calendar?.let{SiteCalendar.validateRestore(this,it)}
            settings.profile?.let{BackupProfile.validateRestore(prefs,it)}
        }
        val old=prefs.getString("site_play_shared_tree",null)
        val edit=prefs.edit().putString("ui_language",restored.ui).putString("document_language",restored.document).putString("default_currency",restored.currency).putBoolean("skip_welcome",true).putBoolean("onboarding_complete",true)
            .remove("site_play_shared_tree").remove("tep_tree_authorization").remove("tep_tree_scoped").remove("tep_device")
        if(restored.workspace==null)edit.remove("tep_workspace") else edit.putString("tep_workspace",restored.workspace)
        val settingsSaved=runCatching{
            restored.profile?.let{BackupProfile.apply(prefs,edit,it)}
            edit.commit()
        }.getOrDefault(false)
        if(old!=null && old!=prefs.getString("site_play_private_tree",null))runCatching{contentResolver.releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)}
        val calendarSaved=runCatching{restored.calendar?.let{SiteCalendar.restore(this,it)}}.isSuccess
        return restored to (settingsSaved && calendarSaved)
    }
    private fun completeSiteRestore(result:Result<Pair<SiteBackup.Settings,Boolean>>){
        busy=false;if(isDestroyed || isFinishing)return
        result.onSuccess{(settings,saved)->
            language=settings.ui
            financeCurrency=defaultCurrency();financeEstimateId=null
            Toast.makeText(this,t(if(saved)267 else 268),Toast.LENGTH_LONG).show()
            refresh()
        }.onFailure{Toast.makeText(this,t(269),Toast.LENGTH_LONG).show()}
    }
    private fun restoreSiteBackup(uri:Uri) {
        if(busy)return
        if(!SitePrivateBackupAccess.mayReadDeviceCopy(hasLocalBackupPremium(),uri)){
            Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return
        }
        busy=true
        worker.execute{
            // Sniff the stream, not the extension: legacy ZIPs are still accepted.
            val result=runCatching<Pair<Pair<SiteBackup.Settings,Boolean>?,File?>>{
                check(SitePrivateBackupAccess.mayReadDeviceCopy(hasLocalBackupPremium(),uri))
                requireNotNull(contentResolver.openInputStream(uri)).buffered().use{input->
                    input.mark(8)
                    val header=ByteArray(8)
                    java.io.DataInputStream(input).readFully(header)
                    input.reset()
                    if(!header.contentEquals("TSITEENC".toByteArray(Charsets.US_ASCII))){
                        check(hasLocalBackupPremium())
                        return@use Pair(restoreSiteBackupData(input),null as File?)
                    }
                    val file=File.createTempFile("site-encrypted-import-",".tmp",cacheDir)
                    try{
                        file.outputStream().use{out->
                            val buffer=ByteArray(65536);var count=0L
                            while(true){
                                val n=input.read(buffer);if(n<0)break
                                count+=n;require(count<=541L*1024*1024)
                                out.write(buffer,0,n)
                            }
                        }
                        Pair(null,file)
                    }catch(e:Throwable){file.delete();throw e}
                }
            }
            runOnUiThread{
                busy=false
                if(isDestroyed || isFinishing){result.getOrNull()?.second?.delete();return@runOnUiThread}
                result.onSuccess{(restored,file)->
                    if(file==null)completeSiteRestore(Result.success(requireNotNull(restored)))
                    else legacyBackupPassword({file.delete()}){password->restoreEncryptedLocal(file,password)}
                }.onFailure{completeSiteRestore(Result.failure(it))}
            }
        }
    }
    private fun restoreEncryptedLocal(file:File,password:CharArray){
        if(!hasLocalBackupPremium()){
            password.fill(' ');file.delete();Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return
        }
        busy=true
        worker.execute{
            val result=runCatching{
                check(hasLocalBackupPremium())
                val stage=kotlin.io.path.createTempDirectory(cacheDir.toPath(),"site-local-restore-").toFile()
                try{
                    val zip=File(stage,"data.zip")
                    BackupEncryption.decrypt(file,zip,password)
                    check(hasLocalBackupPremium())
                    zip.inputStream().use{restoreSiteBackupData(it)}
                }finally{stage.deleteRecursively()}
            }
            password.fill(' ');file.delete()
            runOnUiThread{completeSiteRestore(result)}
        }
    }
    private var drivePreviewCancelled:java.util.concurrent.atomic.AtomicBoolean?=null
    private fun openDrivePdf(
        allowed: () -> Boolean = {true}, name:String?=null, commonActions:Boolean=false,
        document: () -> Uri
    ) {
        if(busy)return
        busy=true
        val cancelled=java.util.concurrent.atomic.AtomicBoolean()
        drivePreviewCancelled=cancelled
        fun authorized()=!cancelled.get() && allowed()
        worker.execute{
            var local:File?=null
            val result=runCatching {
                check(authorized())
                val uri=document()
                require(uri.scheme=="content" && !uri.authority.isNullOrBlank())
                check(authorized())
                val sizeColumn=android.provider.OpenableColumns.SIZE
                val size=runCatching{
                    contentResolver.query(uri,arrayOf(sizeColumn),null,null,null)?.use{cursor->
                        if(cursor.moveToFirst() && !cursor.isNull(0))cursor.getLong(0).takeIf{it>=0} else null
                    }
                }.getOrNull()
                check(authorized())
                requireNotNull(contentResolver.openInputStream(uri)).use {
                    DrivePdfPreview.prepare(cacheDir,uri,it,size,::authorized).also{prepared->
                        local=(prepared as? DrivePdfPreview.Prepared.InApp)?.file
                    }
                }
            }.onFailure{local?.delete()}
            runOnUiThread{
                drivePreviewCancelled=null
                busy=false
                if(isDestroyed || isFinishing || !authorized()){
                    (result.getOrNull() as? DrivePdfPreview.Prepared.InApp)?.file?.delete()
                    return@runOnUiThread
                }
                result.mapCatching{prepared->
                    when(prepared){
                        is DrivePdfPreview.Prepared.InApp ->
                            previewPdf(prepared.file,allowSave=commonActions,sharedName=name,allowed=allowed)
                        is DrivePdfPreview.Prepared.External ->
                            startActivity(DrivePdfPreview.viewerIntent(prepared.uri))
                    }
                }.onFailure{local?.delete();Toast.makeText(this,DrivePdfLabels.get(language).failure,Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun browseDrivePdfFolder(connected:String,trail:List<SafWorkspace.PdfItem> = emptyList()) {
        fun allowed()=sharedWorkspaceAllowed() && workspaceFolder()==connected
        if(busy || trail.size>32 || !allowed())return
        val transport=SafWorkspace(contentResolver,Uri.parse(connected))
        busy=true
        worker.execute{
            val result=runCatching{
                check(allowed())
                check(!WorkspaceAccess.providerOverlap(contentResolver,connected,prefs.getString("site_play_private_tree",null)))
                transport.pdfItems(trail)
            }
            runOnUiThread{
                busy=false
                if(isDestroyed || isFinishing || !allowed())return@runOnUiThread
                val items=result.getOrDefault(emptyList())
                val title=trail.lastOrNull()?.let{DrivePdfPreview.displayName(it.name)} ?: SharedPdfPicker.ROOT_TITLE
                SharedPdfPicker.show(
                    activity=this, builder=workDialog(), title=title, language=language,
                    entries=items.map{SharedPdfPicker.caption(it.name,it.folder)},
                    status=when {
                        result.isFailure -> t(18)
                        items.isEmpty() -> t(15)
                        else -> null
                    },
                    select={ i ->
                        val item=items[i]
                        if(item.folder)browseDrivePdfFolder(connected,trail+item)
                        else openDrivePdf(::allowed,item.name,commonActions=true){
                            check(!WorkspaceAccess.providerOverlap(contentResolver,connected,prefs.getString("site_play_private_tree",null)))
                            transport.pdfDocumentUri(trail,item)
                        }
                    },
                    refresh={browseDrivePdfFolder(connected,trail)},
                    back={if(trail.isNotEmpty())browseDrivePdfFolder(connected,trail.dropLast(1))},
                )
            }
        }
    }
    private fun documentLabel(v:WorkspaceDocument)=v.title+" · "+v.sourceApp+" · "+v.createdAt.take(10)+" · "+v.bytes+" B"
    private fun chooseLocalDocumentProject(readOnly:Boolean=false) {
        val workspace=prefs.getString("tep_workspace",null)
        val localProjects=projects.toList()
        if(workspace==null || localProjects.isEmpty()){Toast.makeText(this,t(15),Toast.LENGTH_LONG).show();return}
        if(workRestricted())return
        workDialog().setTitle(t(258)).setItems(localProjects.map{it.name+" · "+it.street}.toTypedArray()){_,i->
            val project=localProjects[i].id;busy=true;worker.execute{
                val result=runCatching{dao.workspaceDocuments(project,workspace)}
                runOnUiThread{
                    busy=false;if(isDestroyed || isFinishing || workRestricted())return@runOnUiThread
                    result.onSuccess{rows->
                        if(rows.isEmpty()){Toast.makeText(this,t(15),Toast.LENGTH_LONG).show();return@onSuccess}
                        workDialog().setTitle(t(258)).setItems(rows.map{documentLabel(it)}.toTypedArray()){_,j->openWorkspacePdf(rows[j],allowSave=!readOnly)}.show()
                    }.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
                }
            }
        }.show()
    }
    private fun openWorkspacePdf(v:WorkspaceDocument,allowSave:Boolean=true) {
        if(workRestricted())return
        busy=true;worker.execute{
            val result=runCatching {
                val original=WorkspaceLocalPdf.verified(filesDir,v)
                val temp=File(cacheDir,"shared-"+java.util.UUID.randomUUID()+".pdf")
                try{original.copyTo(temp,overwrite=false);temp}catch(e:Exception){temp.delete();throw e}
            }
            runOnUiThread{
                busy=false;if(isDestroyed || isFinishing || workRestricted()){result.getOrNull()?.delete();return@runOnUiThread}
                result.onSuccess{previewPdf(it,allowSave=allowSave,exportName=v.title)}.onFailure{Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()}
            }
        }
    }
    private fun pickSharedFolder() {
        if(!sharedWorkspaceAllowed() || busy)return
        sharedFolderPickerAuthorization=driveAuthorization() ?: return
        try{
            startActivityForResult(WorkspaceAccess.sharedPickerIntent(),WorkspaceAccess.SHARED_FOLDER_REQUEST)
        }catch(e:Exception){
            sharedFolderPickerAuthorization=null
            Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
        }
    }
    private fun finishSharedFolderPicker(resultCode:Int,data:Intent?) {
        val pickerAuthorization=sharedFolderPickerAuthorization
        sharedFolderPickerAuthorization=null
        val currentAuthorization=driveAuthorization()
        val previous=prefs.getString("site_play_shared_tree",null)
        val privateTree=prefs.getString("site_play_private_tree",null)
        val result=runCatching {
            WorkspaceAccess.acceptSharedPickerResult(resultCode,data,pickerAuthorization,currentAuthorization,previous,privateTree,
                contentResolver::takePersistableUriPermission,
                {WorkspaceAccess.persistedForSharedRead(contentResolver,it)},
                {tree,authorization->prefs.edit().putString("site_play_shared_tree",tree).putString("tep_tree_authorization",authorization)
                    .remove("tep_tree_scoped").apply()},
                {tree,flags->WorkspaceAccess.releaseShared(contentResolver,tree,flags)})
        }
        if(result.isFailure)Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
        if(result.getOrNull()==true)render()
    }
    private fun chooseLanguage(key: String, title: Int) {
        val codes=Labels.names.keys.toList()
        val current=if(key=="document_language")defaultDocumentLanguage() else language
        workDialog().setTitle(if(key=="document_language")pdfLanguageTitle() else t(title)).setSingleChoiceItems(Labels.names.values.toTypedArray(),codes.indexOf(current).coerceAtLeast(0)) { d,index ->
            if(!prefs.edit().putString(key,codes[index]).commit()){Toast.makeText(this,t(18),Toast.LENGTH_LONG).show();return@setSingleChoiceItems}
            if(key=="ui_language") language=codes[index]; d.dismiss(); render()
        }.setNegativeButton(t(14),null).show()
    }
}
