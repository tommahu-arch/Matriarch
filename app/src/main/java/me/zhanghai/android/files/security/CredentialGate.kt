/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.security

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/**
 * With "Require fingerprint" on, saved credentials (passwords, private keys, tokens) are used and
 * shown only after the fingerprint or screen lock, which stays valid for a few minutes of use.
 * This guards a phone that is unlocked in someone else's hand; the Keystore encryption of the
 * stored data is what guards the file itself.
 */
object CredentialGate {
    private const val AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    private const val TIMEOUT_MILLIS = 5 * 60_000L

    @Volatile
    private var unlockedAt = Long.MIN_VALUE / 2

    val isEnabled: Boolean
        get() = Settings.SECURITY_REQUIRE_UNLOCK.valueCompat

    val isUnlocked: Boolean
        get() = !isEnabled || SystemClock.elapsedRealtime() - unlockedAt < TIMEOUT_MILLIS

    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) ==
            BiometricManager.BIOMETRIC_SUCCESS

    internal fun markUnlockedIfUnlock(request: PromptRequest?) {
        if (request is PromptRequest.Unlock) {
            markUnlocked()
        }
    }

    internal fun markUnlocked() {
        unlockedAt = SystemClock.elapsedRealtime()
    }

    /** Called on a background thread before saved credentials are handed out. */
    fun ensureUnlocked() {
        if (!isEnabled) {
            return
        }
        synchronized(UserPrompt.lock) {
            if (isUnlocked) {
                markUnlocked()
                return
            }
            if (UserPrompt.ask(PromptRequest.Unlock) != true) {
                throw CredentialsLockedException()
            }
            markUnlocked()
        }
    }

    /** [intent] itself when unlocked, else an activity that asks first and then starts it. */
    fun protect(intent: Intent): Intent =
        if (isUnlocked) intent else PromptActivity.createForwardIntent(intent)

    /** Asks for the fingerprint or screen lock; [onSuccess] runs on the main thread. */
    fun authenticate(
        activity: FragmentActivity,
        title: CharSequence,
        onFailure: () -> Unit = {},
        onSuccess: () -> Unit
    ) {
        val prompt = BiometricPrompt(
            activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    markUnlocked()
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onFailure()
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(application.getString(R.string.security_unlock_subtitle))
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build()
        )
    }
}
