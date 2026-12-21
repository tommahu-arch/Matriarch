/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import me.zhanghai.android.files.app.application

/**
 * The key that [SecretBox] encrypts everything with: 32 random bytes in `filesDir/master_key`
 * (left out of backups), wrapped in one of two ways.
 *
 * - `auth:` by a hardware Keystore key that needs the fingerprint or screen lock for every use
 *   ([authCipher]): nothing, this app included, can unwrap it without the user, and it is
 *   unwrapped once each time the app starts and then kept in memory.
 * - `plain:` by a Keystore key that needs no authentication, while "Require fingerprint" is off
 *   or the phone has no screen lock. This is what an older version did for everything.
 *
 * Switching between the two only rewraps this key; the data stays as it is. The key in memory
 * can still be read by something with root that can read this process.
 */
object MasterKey {
    private const val FILE_NAME = "master_key"
    private const val AUTH_ALIAS = "matriarch_master_auth_key"
    private const val AUTH_PREFIX = "auth:"
    private const val PLAIN_PREFIX = "plain:"
    private const val IV_LENGTH = 12

    private val file: File
        get() = File(application.filesDir, FILE_NAME)

    @Volatile
    private var bytes: ByteArray? = null

    private val unlockListeners = CopyOnWriteArrayList<() -> Unit>()

    /** [listener] runs when the key has become available, on an unspecified thread. */
    fun addUnlockListener(listener: () -> Unit) {
        unlockListeners.add(listener)
    }

    /** Whether the key is wrapped by the fingerprint-bound key. */
    @Synchronized
    fun isAuthWrapped(): Boolean = file.isFile && file.readText().startsWith(AUTH_PREFIX)

    /** Wrapped by the hardware key and unwrapped in this run: what "unlocked" means with the gate on. */
    val isUnlockedByAuth: Boolean
        get() = bytes != null && isAuthWrapped()

    /** True while the key is wrapped by the fingerprint-bound key and not yet unwrapped. */
    val isLocked: Boolean
        get() = bytes == null && isAuthWrapped()

    /** The key; creates it on first use. Throws [CredentialsLockedException] while locked. */
    @Synchronized
    fun get(): SecretKey {
        bytes?.let { return SecretKeySpec(it, "AES") }
        if (!file.isFile) {
            create()
        } else {
            val text = file.readText()
            if (text.startsWith(AUTH_PREFIX)) {
                throw CredentialsLockedException()
            }
            try {
                bytes = SecretBox.unwrapWithLegacy(Base64.decode(text.removePrefix(PLAIN_PREFIX).trim(), Base64.NO_WRAP))
            } catch (e: Exception) {
                throw IOException("The master key cannot be read", e)
            }
        }
        return SecretKeySpec(bytes!!, "AES")
    }

    /** First use, or the first start after an older version: a new key, wrapped plain, and the old data moved to it. */
    private fun create() {
        val master = ByteArray(32).also { SecureRandom().nextBytes(it) }
        write(PLAIN_PREFIX, SecretBox.wrapWithLegacy(master))
        bytes = master
        try {
            SecretMigration.run()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun write(prefix: String, wrapped: ByteArray) {
        val temp = File(file.parentFile, "$FILE_NAME.tmp")
        java.io.FileOutputStream(temp).use {
            it.write((prefix + Base64.encodeToString(wrapped, Base64.NO_WRAP)).toByteArray())
            it.fd.sync()
        }
        if (!temp.renameTo(file)) {
            throw IOException("Cannot save the master key")
        }
    }

    private fun authKeySpec(): KeyGenParameterSpec =
        KeyGenParameterSpec.Builder(
            AUTH_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(false)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Every use needs the fingerprint (strong) or the screen lock.
                    setUserAuthenticationParameters(
                        0,
                        KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
                    )
                } else {
                    @Suppress("DEPRECATION")
                    setUserAuthenticationValidityDurationSeconds(-1)
                }
            }
            .build()

    private fun authKey(create: Boolean): SecretKey? {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(AUTH_ALIAS, null) as SecretKey?)?.let { return it }
        if (!create) {
            return null
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(authKeySpec())
        return generator.generateKey()
    }

    /**
     * A cipher for the fingerprint prompt: to wrap the key when it is not auth-wrapped yet (a new
     * hardware key is made), else to unwrap it. Throws if the hardware key is gone.
     */
    @Synchronized
    fun authCipher(): Cipher {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        if (!isAuthWrapped()) {
            get()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(AUTH_ALIAS)
            cipher.init(Cipher.ENCRYPT_MODE, authKey(create = true))
        } else {
            val wrapped = Base64.decode(file.readText().removePrefix(AUTH_PREFIX).trim(), Base64.NO_WRAP)
            val key = authKey(create = false) ?: throw IOException("The hardware key is gone")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, wrapped, 0, IV_LENGTH))
        }
        return cipher
    }

    /** Completes what [authCipher] began with the cipher the fingerprint prompt authorised. */
    @Synchronized
    fun finishAuth(cipher: Cipher) {
        if (!isAuthWrapped()) {
            val master = bytes ?: throw IOException("No master key to wrap")
            write(AUTH_PREFIX, cipher.iv + cipher.doFinal(master))
            // Only the hardware key opens it now; the data is under it too, so retire the old key.
            val clean = try {
                SecretMigration.run()
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
            if (clean) {
                SecretBox.deleteLegacyKey()
            }
        } else {
            val wrapped = Base64.decode(file.readText().removePrefix(AUTH_PREFIX).trim(), Base64.NO_WRAP)
            bytes = cipher.doFinal(wrapped, IV_LENGTH, wrapped.size - IV_LENGTH)
        }
        unlockListeners.forEach { it() }
    }

    /** Turns "Require fingerprint" off: needs the key in memory, i.e. unlocked. */
    @Synchronized
    fun wrapPlain() {
        if (!isAuthWrapped()) {
            return
        }
        val master = bytes ?: throw CredentialsLockedException()
        write(PLAIN_PREFIX, SecretBox.wrapWithLegacy(master))
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(AUTH_ALIAS)
    }
}
