package fi.vladi.tarkastussite

import android.app.KeyguardManager
import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Only the opt-in flag survives a new activity. Neither biometrics nor the unlock result are stored. */
internal class SiteLockSession {
    private var verified = false
    fun locked(enabled: Boolean): Boolean = enabled && !verified
    fun authenticated() { verified = true }
}

internal object SiteBiometric {
    const val PREFERENCE = "biometric_app_lock"
    const val LOCK_HEADING_TAG = "site-app-lock-heading"
    const val CREDENTIAL_REQUEST = 1933
    private const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_STRONG

    fun available(context: Context): Boolean = runCatching {
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    fun hasDeviceCredential(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    @Suppress("DEPRECATION")
    fun requestDeviceCredential(activity: FragmentActivity, message: String): Boolean = runCatching {
        val keyguard = requireNotNull(activity.getSystemService(KeyguardManager::class.java))
        val intent = requireNotNull(keyguard.createConfirmDeviceCredentialIntent("Tarkastus Site", message))
        activity.startActivityForResult(intent, CREDENTIAL_REQUEST)
    }.isSuccess

    fun prompt(activity: FragmentActivity, copy: SiteBiometricCopy, success: () -> Unit, failure: () -> Unit) {
        if (!available(activity)) {
            failure()
            return
        }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = success()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = failure()
            })
        runCatching {
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
                .setTitle("Tarkastus Site")
                .setSubtitle(copy.verify)
                .setNegativeButtonText(copy.cancel)
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build())
        }.onFailure { failure() }
    }
}
