/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.security

import androidx.core.content.edit
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.app.defaultSharedPreferences
import me.zhanghai.android.files.compat.PreferenceManagerCompat
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.asBase64
import me.zhanghai.android.files.util.toByteArray

/**
 * Moves the stored servers from the default settings file, where they were plain Base64, to the
 * file that is excluded from backups, encrypted. Runs at every start; does nothing once moved.
 */
fun migrateStoragesToSecureFile() {
    try {
        encryptFtpServerPassword()
        moveStoragesToSecureFile()
        // Anything an older version left under the old key moves to the master key (a no-op when none).
        if (!MasterKey.isLocked) {
            SecretMigration.run()
        }
    } catch (e: CredentialsLockedException) {
        // Locked: nothing that is still plain can be handled before the unlock; the next start will.
    }
}

private fun encryptFtpServerPassword() {
    val key = application.getString(R.string.pref_key_ftp_server_password)
    val value = defaultSharedPreferences.getString(key, null)
    if (!value.isNullOrEmpty() && !SecretBox.isEncrypted(value)) {
        defaultSharedPreferences.edit { putString(key, SecretBox.encryptString(value)) }
    }
}

private fun moveStoragesToSecureFile() {
    val key = application.getString(R.string.pref_key_storages)
    val oldValue = defaultSharedPreferences.getString(key, null) ?: return
    val secure = application.getSharedPreferences(
        "${PreferenceManagerCompat.getDefaultSharedPreferencesName(application)}_" +
            Settings.SECURE_FILE_SUFFIX,
        PreferenceManagerCompat.defaultSharedPreferencesMode
    )
    if (!secure.contains(key)) {
        val bytes = if (SecretBox.isEncrypted(oldValue)) {
            return
        } else {
            oldValue.asBase64().toByteArray()
        }
        // commit(): the old copy is only removed once the new one is on disk.
        if (!secure.edit().putString(key, SecretBox.encrypt(bytes)).commit()) {
            return
        }
    }
    defaultSharedPreferences.edit { remove(key) }
}
