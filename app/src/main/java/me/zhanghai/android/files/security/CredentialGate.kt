/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.security

import android.content.Context
import android.content.Intent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import android.os.Build
import androidx.fragment.app.FragmentActivity
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/**
 * With "Require fingerprint" on, the key that encrypts the saved credentials (passwords, private
 * keys, tokens; see [MasterKey]) is released by the fingerprint or screen lock, once each time the
 * app starts. Until then nobody, this app included, can decrypt them. [isUnlocked] is true when
 * the key is in memory.
 */
object CredentialGate {
    /** Hardware keys can be used with a fingerprint prompt only with strong biometrics before Android 11. */
    private val AUTHENTICATORS =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        }

    /** On unless the user turned it off, and only where the phone has a fingerprint or a screen lock. */
    val isEnabled: Boolean
        get() = Settings.SECURITY_REQUIRE_UNLOCK.valueCompat && isAvailable(application)

    val isUnlocked: Boolean
        get() = !isEnabled || MasterKey.isUnlockedByAuth

    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) ==
            BiometricManager.BIOMETRIC_SUCCESS

    internal fun markUnlockedIfUnlock(request: PromptRequest?) {
        // The key is released by the prompt itself, in authenticate().
    }

    /** Called on a background thread before saved credentials are handed out. */
    fun ensureUnlocked() {
        if (!isEnabled) {
            return
        }
        synchronized(UserPrompt.lock) {
            if (isUnlocked) {
                return
            }
            if (UserPrompt.ask(PromptRequest.Unlock) != true || !isUnlocked) {
                throw CredentialsLockedException()
            }
        }
    }

    /** [intent] itself when unlocked, else an activity that asks first and then starts it. */
    fun protect(intent: Intent): Intent =
        if (isUnlocked) intent else PromptActivity.createForwardIntent(intent)

    /**
     * Asks for the fingerprint or screen lock, which releases the master key (or, the first time,
     * wraps it with the hardware key); [onSuccess] runs on the main thread.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: CharSequence,
        onFailure: () -> Unit = {},
        onSuccess: () -> Unit
    ) {
        val cipher = try {
            MasterKey.authCipher()
        } catch (e: Exception) {
            e.printStackTrace()
            android.widget.Toast.makeText(
                activity, activity.getString(R.string.security_unlock_key_error, e.message ?: e.javaClass.simpleName),
                android.widget.Toast.LENGTH_LONG
            ).show()
            onFailure()
            return
        }
        val prompt = BiometricPrompt(
            activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val authorised = result.cryptoObject?.cipher
                    try {
                        MasterKey.finishAuth(authorised ?: throw IllegalStateException("No cipher"))
                    } catch (e: Exception) {
                        e.printStackTrace()
                        android.widget.Toast.makeText(
                            activity,
                            activity.getString(R.string.security_unlock_key_error, e.message ?: e.javaClass.simpleName),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        onFailure()
                        return
                    }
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
                .build(),
            BiometricPrompt.CryptoObject(cipher)
        )
    }
}
