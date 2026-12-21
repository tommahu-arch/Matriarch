/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import android.util.Base64
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.security.SecretBox
import java.io.File
import java.io.IOException
import java.security.SecureRandom

/**
 * The password of the encrypted rclone config: random, made on first use, kept encrypted with the
 * Android Keystore key ([SecretBox]) in `filesDir/rclone_config_key`, which backups exclude. It is
 * handed to rclone in `RCLONE_CONFIG_PASS`.
 */
object RcloneConfigKey {
    private val file: File
        get() = File(application.filesDir, "rclone_config_key")

    @Synchronized
    @Throws(IOException::class)
    fun get(): String {
        val file = file
        if (file.isFile) {
            return try {
                SecretBox.decryptString(file.readText())
            } catch (e: Exception) {
                throw IOException("The key of the rclone configuration cannot be read", e)
            }
        }
        val password = Base64.encodeToString(
            ByteArray(32).also { SecureRandom().nextBytes(it) },
            Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE
        )
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(SecretBox.encryptString(password))
        if (!temp.renameTo(file)) {
            throw IOException("Could not save the key of the rclone configuration")
        }
        return password
    }
}
