package com.inbakumar.finance.app.lock

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Wraps the system unlock sheet. Create it in onCreate (BiometricPrompt needs that).
 * The phone's PIN, pattern or password is always offered as the backup.
 */
class AppLock(activity: FragmentActivity, onSuccess: () -> Unit, onError: (String) -> Unit) {
    private val manager = BiometricManager.from(activity)

    // Strong biometrics with a PIN fallback is only supported from Android 11; Android 10 uses weak + PIN.
    private val authenticators =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        else BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    private val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) =
                onError(errString.toString())
        },
    )

    /** False when the phone has no screen lock at all, so there is nothing to check against. */
    fun isAvailable(): Boolean = manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    fun show() {
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Finance")
                .setSubtitle("Use your fingerprint or phone PIN")
                .setAllowedAuthenticators(authenticators)
                .build(),
        )
    }
}
