/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts what the app stores about servers (passwords, private keys, tokens) with AES-256-GCM.
 * Values starting with [PREFIX] use the [MasterKey], which with "Require fingerprint" is released
 * only by the fingerprint or screen lock, once each time the app starts. Values starting with
 * [LEGACY_PREFIX] were made by older versions with a Keystore key that needed no authentication;
 * they are still read, and [SecretMigration] rewrites them.
 */
object SecretBox {
    const val PREFIX = "enc2:"
    const val LEGACY_PREFIX = "enc1:"
    private const val LEGACY_ALIAS = "matriarch_storage_key"
    private const val IV_LENGTH = 12

    /** The Keystore key that needs no authentication: wraps the master key when the gate is off. */
    internal fun legacyKey(create: Boolean = true): SecretKey? {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(LEGACY_ALIAS, null) as SecretKey?)?.let { return it }
        if (!create) {
            return null
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                LEGACY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    internal fun deleteLegacyKey() {
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(LEGACY_ALIAS)
    }

    fun isEncrypted(value: String): Boolean =
        value.startsWith(PREFIX) || value.startsWith(LEGACY_PREFIX)

    fun isLegacy(value: String): Boolean = value.startsWith(LEGACY_PREFIX)

    /** Throws [CredentialsLockedException] while the master key is locked. */
    fun encrypt(plain: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, MasterKey.get())
        }
        return PREFIX + Base64.encodeToString(cipher.iv + cipher.doFinal(plain), Base64.NO_WRAP)
    }

    /** Throws if the value cannot be read: locked ([CredentialsLockedException]), or another phone's key. */
    fun decrypt(value: String): ByteArray {
        val key = if (isLegacy(value)) {
            legacyKey(create = false) ?: throw CredentialsLockedException()
        } else {
            MasterKey.get()
        }
        val bytes = Base64.decode(value.substring(PREFIX.length), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, IV_LENGTH))
        }
        return cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH)
    }

    fun encryptString(plain: String): String = encrypt(plain.toByteArray(Charsets.UTF_8))

    fun decryptString(value: String): String = String(decrypt(value), Charsets.UTF_8)

    /** AES-GCM with the legacy key, for [MasterKey] wrapping: IV followed by the data. */
    internal fun wrapWithLegacy(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, legacyKey())
        }
        return cipher.iv + cipher.doFinal(plain)
    }

    internal fun unwrapWithLegacy(bytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, legacyKey(create = false), GCMParameterSpec(128, bytes, 0, IV_LENGTH))
        }
        return cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH)
    }
}
