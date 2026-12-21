/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.security

import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.File
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.app.defaultSharedPreferences
import me.zhanghai.android.files.compat.PreferenceManagerCompat
import me.zhanghai.android.files.settings.Settings
import org.json.JSONArray

/**
 * Rewrites everything that older versions encrypted with the unauthenticated Keystore key
 * (`enc1:`) under the [MasterKey] (`enc2:`). Safe to run again: it only touches `enc1:` values.
 */
object SecretMigration {
    /** Returns true when nothing is left under the old key. */
    @Synchronized
    fun run(): Boolean {
        var clean = true
        val secure = application.getSharedPreferences(
            "${PreferenceManagerCompat.getDefaultSharedPreferencesName(application)}_" +
                Settings.SECURE_FILE_SUFFIX,
            PreferenceManagerCompat.defaultSharedPreferencesMode
        )
        for (prefs in listOf(defaultSharedPreferences, secure)) {
            clean = migratePrefs(prefs) && clean
        }
        clean = migrateHostKeys() && clean
        clean = migrateRcloneKey() && clean
        return clean
    }

    private fun migratePrefs(prefs: SharedPreferences): Boolean {
        var clean = true
        for ((key, value) in prefs.all) {
            if (value !is String || !SecretBox.isLegacy(value)) {
                continue
            }
            try {
                val encrypted = SecretBox.encrypt(SecretBox.decrypt(value))
                // commit(): the old value stays until the new one is on disk.
                clean = prefs.edit().putString(key, encrypted).commit() && clean
            } catch (e: Exception) {
                e.printStackTrace()
                clean = false
            }
        }
        return clean
    }

    private fun migrateHostKeys(): Boolean {
        val file = File(application.filesDir, "sftp_server_host_keys.json")
        if (!file.isFile) {
            return true
        }
        return try {
            val array = JSONArray(file.readText())
            var changed = false
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val secret = item.getString("secret")
                if (SecretBox.isLegacy(secret)) {
                    item.put("secret", SecretBox.encrypt(SecretBox.decrypt(secret)))
                    changed = true
                }
            }
            if (changed) {
                writeAtomically(file, array.toString())
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun migrateRcloneKey(): Boolean {
        val file = File(application.filesDir, "rclone_config_key")
        if (!file.isFile) {
            return true
        }
        return try {
            val value = file.readText()
            if (SecretBox.isLegacy(value)) {
                writeAtomically(file, SecretBox.encrypt(SecretBox.decrypt(value)))
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun writeAtomically(file: File, text: String) {
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(text)
        check(temp.renameTo(file)) { "Cannot save ${file.name}" }
    }
}
