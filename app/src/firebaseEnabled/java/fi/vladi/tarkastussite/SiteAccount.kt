package fi.vladi.tarkastussite

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import androidx.credentials.*
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.functions.FirebaseFunctions
import com.android.billingclient.api.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.security.SecureRandom

/** Real checkout is disabled until Site's own Play product and verification backend are configured. */
internal class SiteAccount(private val activity:Activity) {
    val enabled=true
    val checkoutEnabled=BuildConfig.SITE_CHECKOUT
    val trialServerEnabled=BuildConfig.SITE_TRIAL_SERVER
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var running=false
    private var billing:SiteBilling?=null
    private var details:ProductDetails?=null
    private var offer:ProductDetails.SubscriptionOfferDetails?=null
    private var purchase:Purchase?=null
    private var permit:String?=null
    @Volatile private var lease:PremiumLease?=null
    @Volatile private var trialLease:PremiumLease?=null
    private var trialRefreshing=false
    private var trialGeneration=0L
    private val trialStore by lazy { SiteOfflinePremiumStore(activity.applicationContext,trial=true) }
    private var generation=0L
    private var refreshing=false
    private var queuedRefresh:(()->Unit)?=null
    private fun drainRefresh(){
        if(closed || running || refreshing)return
        val next=queuedRefresh ?: return
        queuedRefresh=null
        refresh(next)
    }
    private var closed=false
    var price:String?=null
        private set
    var pending=false
        private set
    private var freeKnown=false
    val registrationReady:Boolean get()=checkoutEnabled && !refreshing && purchase!=null && permit!=null && !status().signedIn
    val purchaseReady:Boolean get()=checkoutEnabled && !refreshing && !running && freeKnown && details!=null && offer!=null && !pending && purchase==null && !registrationReady
    private val storage=activity.getSharedPreferences("site_registration_private",Context.MODE_PRIVATE)
    private val developerMode by lazy {
        DeveloperPremium.selection(activity.getSharedPreferences("site_developer_test_private",Context.MODE_PRIVATE))
    }
    fun developerFree():Boolean=BuildConfig.SITE_DEVELOPER_TEST && developerMode.free(true,status())
    fun setDeveloperFree(free:Boolean):Boolean =
        BuildConfig.SITE_DEVELOPER_TEST && developerMode.select(true,status(),free)
    private fun resetDeveloperMode(){
        if(BuildConfig.SITE_DEVELOPER_TEST)developerMode.reset()
    }
    private fun hex(bytes:ByteArray)=bytes.joinToString(""){"%02x".format(it.toInt() and 255)}
    private fun hash(value:String)=hex(MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)))
    private val session by lazy {
        storage.getString("session",null)?.takeIf{it.matches(Regex("[a-f0-9]{64}"))}
            ?:hex(ByteArray(32).also{SecureRandom().nextBytes(it)}).also{check(storage.edit().putString("session",it).commit())}
    }
    private fun firebaseApp():FirebaseApp {
        val app=FirebaseApp.getApps(activity.applicationContext).firstOrNull{it.name=="[DEFAULT]"}
            ?:requireNotNull(FirebaseApp.initializeApp(activity.applicationContext))
        require(app.options.projectId=="tarkastus-site")
        return app
    }
    private fun auth():FirebaseAuth = FirebaseAuth.getInstance(firebaseApp())
    private val trialAppCheck by lazy {
        check(trialServerEnabled)
        FirebaseAppCheck.getInstance(firebaseApp()).apply{
            installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        }
    }
    private suspend fun callTrial(values:Map<String,Any>):Map<*,*> {
        require(trialServerEnabled)
        trialAppCheck.getAppCheckToken(false).await()
        return FirebaseFunctions.getInstance(firebaseApp(),"europe-west1")
            .getHttpsCallable("verifySiteTrial").call(values).await().data as Map<*,*>
    }
    private suspend fun call(name:String,values:Map<String,Any>):Map<*,*> {
        require(checkoutEnabled)
        auth()
        return FirebaseFunctions.getInstance("europe-west1").getHttpsCallable(name).call(values).await().data as Map<*,*>
    }
    fun status():AccountStatus=runCatching {
        val user=auth().currentUser
        AccountStatus(true,user!=null,user?.email,user?.uid,user?.isEmailVerified==true,
            user?.providerData?.any{it.providerId=="google.com"}==true)
    }.getOrElse{AccountStatus(false)}
    fun premium():Boolean {
        val s=status()
        if(DeveloperPremium.eligible(BuildConfig.SITE_DEVELOPER_TEST,s))return developerMode.premium(true,s)
        val now=System.currentTimeMillis()
        val elapsed=SystemClock.elapsedRealtime()
        return (checkoutEnabled && lease?.active(s,now,elapsed)==true) ||
            (trialServerEnabled && trialLease?.active(s,now,elapsed)==true)
    }
    fun verifiedTrial():Boolean {
        val s=status()
        return trialServerEnabled &&
            (trialLease?.active(s,System.currentTimeMillis(),SystemClock.elapsedRealtime())==true || trialStore.active(s))
    }
    private fun clearTrial(){
        trialGeneration++;trialLease=null;trialStore.clear()
    }
    private suspend fun verifyTrial(action:String,uid:String,localTrialEndsAt:Long?=null){
        val s=status()
        require(s.uid==uid && s.verified && trialServerEnabled)
        val fields=mutableMapOf<String,Any>("trialAction" to action)
        if(localTrialEndsAt!=null)fields["localTrialEndsAt"]=localTrialEndsAt
        val request=++trialGeneration
        val response=callTrial(fields)
        val current=status()
        if(closed || request!=trialGeneration || current.uid!=uid || !current.verified)return
        val proof=VerifiedSiteTrial.parse(response,uid,localTrialEndsAt)
        if(proof==null){clearTrial();return}
        val clock=maxOf(System.currentTimeMillis(),proof.serverNow)
        trialLease=if(proof.cloudUntil>clock)PremiumLease.issue(uid,proof.cloudUntil,clock,SystemClock.elapsedRealtime())else null
        trialStore.verified(uid,proof.offlineUntil,proof.serverNow)
    }
    private fun refreshTrial(done:()->Unit):Boolean{
        val s=status()
        val uid=s.uid ?: return false
        if(!trialServerEnabled || trialRefreshing)return false
        trialRefreshing=true
        scope.launch{
            try{
                if(!s.verified)auth().currentUser?.takeIf{it.uid==uid}?.reload()?.await()
                val current=status()
                if(current.uid==uid && current.verified)verifyTrial("status",uid)
            }
            catch(e:CancellationException){throw e}
            catch(e:Exception){/* Preserve valid verified evidence through service failure. */}
            finally{
                trialRefreshing=false
                if(!closed && !activity.isFinishing && !activity.isDestroyed)done()
            }
        }
        return true
    }
    fun startAccountTrial(localTrialEndsAt:Long?,done:(AccountResult)->Unit)=run(done){
        require(trialServerEnabled)
        if(!status().signedIn){
            // Check that this build can attest before creating a user through explicit Google sign-in.
            trialAppCheck.getAppCheckToken(false).await()
            val credential=googleCredential()
            auth().signInWithCredential(GoogleAuthProvider.getCredential(credential.idToken,null)).await()
            resetDeveloperMode();clearLease();offlineStore.clear();clearTrial()
        }
        val s=status()
        verifyTrial("start",requireNotNull(s.uid),localTrialEndsAt)
        require(verifiedTrial())
    }
    private val offlineStore by lazy { SiteOfflinePremiumStore(activity.applicationContext) }
    fun offlinePremium():Boolean {
        val s=status()
        if(DeveloperPremium.eligible(BuildConfig.SITE_DEVELOPER_TEST,s))return developerMode.premium(true,s)
        return premium() || (checkoutEnabled && offlineStore.active(s)) ||
            (trialServerEnabled && trialStore.active(s))
    }
    fun adsAllowed():Boolean {
        val s=status()
        if(DeveloperPremium.eligible(BuildConfig.SITE_DEVELOPER_TEST,s))return !premium()
        if(!checkoutEnabled)return if(trialServerEnabled)!offlinePremium()
            else SiteAdEligibility.withoutBackend(BuildConfig.SITE_DEVELOPER_TEST, BuildConfig.SITE_PRODUCTION_ADS, s)
        return freeKnown && !offlinePremium() && !registrationReady && !pending
    }
    private fun clearLease(){lease=null;freeKnown=false}
    private fun run(done:(AccountResult)->Unit,action:suspend ()->Unit){
        if(running){done(AccountResult.FAILED);return}
        running=true
        generation++
        scope.launch{
            val result=try{action();AccountResult.SUCCESS}
                catch(e:CancellationException){throw e}
                catch(e:GetCredentialCancellationException){AccountResult.CANCELLED}
                catch(e:FirebaseAuthRecentLoginRequiredException){AccountResult.RECENT_LOGIN_REQUIRED}
                catch(e:Exception){AccountResult.FAILED}
                finally{running=false}
            if(!closed && !activity.isFinishing && !activity.isDestroyed){done(result);drainRefresh()}
        }
    }
    private suspend fun googleCredential():GoogleIdTokenCredential {
        val client=activity.getString(R.string.default_web_client_id)
        require(client.endsWith(".apps.googleusercontent.com"))
        val option=GetSignInWithGoogleOption.Builder(client).build()
        val request=GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential=CredentialManager.create(activity).getCredential(activity,request).credential
        require(credential is CustomCredential && credential.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        return GoogleIdTokenCredential.createFrom(credential.data)
    }
    fun signIn(done:(AccountResult)->Unit)=run(done){
        val auth=auth();require(auth.currentUser==null)
        val credential=googleCredential()
        if(BuildConfig.SITE_DEVELOPER_TEST){
            // Preserve the existing tester-only Premium mode, without creating other test accounts.
            require(DeveloperPremium.eligible(true,AccountStatus(true,true,credential.id,"test",true,true)))
            auth.signInWithCredential(GoogleAuthProvider.getCredential(credential.idToken,null)).await()
            if(!DeveloperPremium.eligible(true,status())){auth.signOut();error("Tester required")}
        }else{
            val result=call("signInExistingGoogle",mapOf("idToken" to credential.idToken))
            val token=result["customToken"] as? String ?: error("Premium registration required")
            auth.signInWithCustomToken(token).await()
        }
        resetDeveloperMode();clearLease();offlineStore.clear();clearTrial()
    }
    fun signInEmail(email:String,password:String,done:(AccountResult)->Unit)=run(done){
        require(email.isNotBlank() && password.length>=6)
        auth().signInWithEmailAndPassword(email,password).await()
        resetDeveloperMode();clearLease();offlineStore.clear();clearTrial()
    }
    fun resetPassword(email:String,done:(AccountResult)->Unit)=run(done){
        require(email.isNotBlank())
        auth().sendPasswordResetEmail(email).await()
    }
    fun verifyEmail(done:(AccountResult)->Unit)=run(done){
        requireNotNull(auth().currentUser).sendEmailVerification().await()
    }
    fun refresh(done:()->Unit){
        if(closed || (!checkoutEnabled && !trialServerEnabled)){done();return}
        if(refreshing || running){queuedRefresh=done;return}
        if(!checkoutEnabled){if(!refreshTrial(done))done();return}
        refreshTrial(done)
        refreshing=true
        val request=++generation
        val initialUid=status().uid
        fun current()=!closed && request==generation && status().uid==initialUid
        freeKnown=false
        purchase=null;permit=null;pending=false
        details=null;offer=null;price=null
        val b=billing ?: SiteBilling(activity){_,_->scope.launch{
            if(!closed)refresh(done)
        }}.also{billing=it}
        var offerFinished=false
        var purchasesFinished=false
        fun finish(){
            if(!offerFinished || !purchasesFinished)return
            refreshing=false
            if(!closed && !activity.isDestroyed && !activity.isFinishing){done();drainRefresh()}
        }
        b.connect{result->
            if(!current()){offerFinished=true;purchasesFinished=true;finish();return@connect}
            if(result.responseCode!=BillingClient.BillingResponseCode.OK){offerFinished=true;purchasesFinished=true;finish();return@connect}
            b.queryOffer{result,d,o->
                if(current() && result.responseCode==BillingClient.BillingResponseCode.OK){details=d;offer=o;price=o?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice}
                offerFinished=true;finish()
            }
            b.queryPurchases{result,rows->
                scope.launch{
                    try{
                        if(!current())return@launch
                        if(result.responseCode!=BillingClient.BillingResponseCode.OK)return@launch
                        val user=auth().currentUser
                        if(user!=null)user.reload().await()
                        if(!current())return@launch
                        val uid=auth().currentUser?.uid
                        pending=rows.any{it.purchaseState==Purchase.PurchaseState.PENDING}
                        val usable=rows.filter{it.purchaseState==Purchase.PurchaseState.PURCHASED && !it.isSuspended}
                        if(uid==null){
                            clearLease();permit=null
                            purchase=usable.firstOrNull{it.accountIdentifiers?.obfuscatedAccountId==hash(session)}
                            val p=purchase
                            if(p!=null){
                                val result=call("preparePremiumRegistration",mapOf("purchaseToken" to p.purchaseToken,"session" to session))
                                if(!current())return@launch
                                permit=(result["permit"] as? String)?.takeIf{it.matches(Regex("[a-f0-9]{64}"))}
                            }
                            freeKnown=rows.isEmpty()
                        }else{
                            purchase=null;permit=null
                            val p=usable.firstOrNull{it.accountIdentifiers?.obfuscatedAccountId==hash(uid)} ?: usable.singleOrNull()
                            if(p!=null){
                                val response=call("verifyPremium",mapOf("purchaseToken" to p.purchaseToken))
                                if(!current())return@launch
                                require(response["uid"]==uid && auth().currentUser?.uid==uid)
                                if(response["eligible"]==false){
                                    clearLease();offlineStore.clear();freeKnown=true;return@launch
                                }
                                val expiry=(response["expiresAt"] as Number).toLong()
                                val state=response["state"] as String
                                if(response["eligible"]==true && state in setOf("ACTIVE","CANCELLED","GRACE_PERIOD") && expiry>System.currentTimeMillis()){
                                    val driveLease=PremiumLease.issue(uid,expiry,System.currentTimeMillis(),SystemClock.elapsedRealtime())
                                    lease=driveLease
                                    // Legacy verification still authorizes the existing in-memory lease,
                                    // but only an authenticated server time/period pair survives a restart.
                                    val offlineExpiry=(response["offlineExpiresAt"] as? Number)?.toLong()
                                    val serverTime=(response["verifiedAt"] as? Number)?.toLong()?.takeIf{it>0}
                                    if(offlineExpiry!=null && serverTime!=null && offlineExpiry>serverTime)
                                        offlineStore.verified(uid,offlineExpiry,serverTime)
                                }else if(expiry<=System.currentTimeMillis()){
                                    clearLease();offlineStore.clear()
                                }
                            }else {clearLease();freeKnown=rows.isEmpty()}
                        }
                    }catch(e:CancellationException){throw e}
                    catch(e:Exception){if(current()){purchase=null;permit=null;pending=false}}
                    finally{purchasesFinished=true;finish()}
                }
            }
        }
    }
    fun buy(done:(AccountResult)->Unit){
        if(!purchaseReady || premium()){done(AccountResult.FAILED);return}
        val b=billing ?: run{done(AccountResult.FAILED);return}
        val d=details ?: run{done(AccountResult.FAILED);return}
        val o=offer ?: run{done(AccountResult.FAILED);return}
        val key=hash(status().uid ?: session)
        val ok=runCatching{b.launchPurchase(activity,d,o,key).responseCode==BillingClient.BillingResponseCode.OK}.getOrDefault(false)
        if(ok)freeKnown=false
        done(if(ok)AccountResult.SUCCESS else AccountResult.FAILED)
    }
    fun registerEmail(email:String,password:String,done:(AccountResult)->Unit)=run(done){
        require(registrationReady && email.isNotBlank() && password.length in 8..128)
        val p=requireNotNull(purchase);val ticket=requireNotNull(permit)
        val result=call("completePremiumEmailRegistration",mapOf("purchaseToken" to p.purchaseToken,"session" to session,"permit" to ticket,"email" to email,"password" to password))
        require(result["created"]==true)
        auth().signInWithEmailAndPassword(email,password).await()
        requireNotNull(auth().currentUser).sendEmailVerification().await()
        purchase=null;permit=null;clearLease()
    }
    fun registerGoogle(done:(AccountResult)->Unit)=run(done){
        require(registrationReady)
        val p=requireNotNull(purchase);val ticket=requireNotNull(permit)
        val credential=googleCredential()
        val result=call("completePremiumGoogleRegistration",mapOf("purchaseToken" to p.purchaseToken,"session" to session,"permit" to ticket,"idToken" to credential.idToken))
        auth().signInWithCustomToken(result["customToken"] as String).await()
        purchase=null;permit=null;clearLease()
    }
    private suspend fun clearProvider(){
        try{CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())}
        catch(e:CancellationException){throw e}
        catch(e:Exception){/* Firebase session is already cleared. */}
    }
    fun signOut(done:(AccountResult)->Unit)=run(done){
        auth().signOut();resetDeveloperMode();clearLease();offlineStore.clear();clearTrial();purchase=null;permit=null;clearProvider()
    }
    fun delete(done:(AccountResult)->Unit)=run(done){
        val auth=auth()
        requireNotNull(auth.currentUser).delete().await()
        auth.signOut();resetDeveloperMode();clearLease();offlineStore.clear();clearTrial();purchase=null;permit=null;pending=false;clearProvider()
    }
    fun close(){closed=true;queuedRefresh=null;scope.cancel();billing?.close()}
}
