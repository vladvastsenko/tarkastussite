package fi.vladi.tarkastussite

import android.app.Activity
import androidx.credentials.*
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await

/** Optional identity only; no construction records, billing, Drive or analytics. */
internal class SiteAccount(private val activity:Activity) {
    val enabled=true
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var running=false
    private fun auth():FirebaseAuth {
        val app=FirebaseApp.getApps(activity.applicationContext).firstOrNull{it.name=="[DEFAULT]"}
            ?:requireNotNull(FirebaseApp.initializeApp(activity.applicationContext))
        require(app.options.projectId=="tarkastus-site")
        return FirebaseAuth.getInstance(app)
    }
    fun status():AccountStatus=runCatching {
        val user=auth().currentUser
        AccountStatus(true,user!=null,user?.email,user?.uid,user?.isEmailVerified==true,
            user?.providerData?.any{it.providerId=="google.com"}==true)
    }.getOrElse{AccountStatus(false)}
    private fun run(done:(AccountResult)->Unit,action:suspend ()->Unit){
        if(running){done(AccountResult.FAILED);return}
        running=true
        scope.launch{
            val result=try{action();AccountResult.SUCCESS}
                catch(e:CancellationException){throw e}
                catch(e:GetCredentialCancellationException){AccountResult.CANCELLED}
                catch(e:FirebaseAuthRecentLoginRequiredException){AccountResult.RECENT_LOGIN_REQUIRED}
                catch(e:Exception){AccountResult.FAILED}
                finally{running=false}
            if(!activity.isFinishing && !activity.isDestroyed)done(result)
        }
    }
    fun signIn(done:(AccountResult)->Unit)=run(done){
        val auth=auth()
        require(auth.currentUser==null)
        val client=activity.getString(R.string.default_web_client_id)
        require(client.endsWith(".apps.googleusercontent.com"))
        val option=GetSignInWithGoogleOption.Builder(client).build()
        val request=GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential=CredentialManager.create(activity).getCredential(activity,request).credential
        require(credential is CustomCredential &&
            credential.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        val token=GoogleIdTokenCredential.createFrom(credential.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token,null)).await()
        DeveloperPremium.reset()
    }
    private suspend fun clearProvider(){
        try{CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())}
        catch(e:CancellationException){throw e}
        catch(e:Exception){/* Firebase session is already cleared; next sign-in stays explicit. */}
    }
    fun signOut(done:(AccountResult)->Unit)=run(done){
        auth().signOut();DeveloperPremium.reset();clearProvider()
    }
    fun delete(done:(AccountResult)->Unit)=run(done){
        val auth=auth()
        requireNotNull(auth.currentUser).delete().await()
        auth.signOut();DeveloperPremium.reset();clearProvider()
    }
    fun close(){scope.cancel()}
}
