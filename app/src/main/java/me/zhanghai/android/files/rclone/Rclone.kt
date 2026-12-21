/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import android.system.Os
import me.zhanghai.android.files.app.application
import org.json.JSONObject
import java.io.File
import java.io.IOException

class RcloneException(message: String, val status: Int = 0) : IOException(message)

/**
 * rclone as a library (`librclone.so`, built by rclone/build.sh). Its remote control calls are made
 * through [call]; see https://rclone.org/rc/.
 */
object Rclone {
    private var isLoaded = false

    val configFile: File
        get() = File(application.noBackupFilesDir, "rclone/rclone.conf")

    /** Loads the library, which starts rclone's Go runtime; it stays until the process ends. */
    @Synchronized
    fun ensureLoaded() {
        if (isLoaded) {
            return
        }
        val cacheDir = File(application.cacheDir, "rclone").apply { mkdirs() }
        configFile.parentFile!!.mkdirs()
        // The config is encrypted (an old plain one is converted and wiped); rclone is unlocked with
        // the password below, after the library has loaded, and then saves it encrypted too.
        val configPassword = try {
            RcloneConfig.protectFile(create = true)
            RcloneConfigKey.get()
        } catch (e: IOException) {
            throw RcloneException("The rclone configuration cannot be protected: ${e.message}", 0)
        }
        // Go reads the environment when the library is loaded, and Android has no home directory.
        Os.setenv("HOME", application.filesDir.path, true)
        Os.setenv("TMPDIR", cacheDir.path, true)
        Os.setenv("RCLONE_CONFIG", configFile.path, true)
        Os.setenv("RCLONE_CACHE_DIR", cacheDir.path, true)
        try {
            System.loadLibrary("rclone")
        } catch (e: UnsatisfiedLinkError) {
            throw RcloneException("Rclone is not included in this build for this device", 0).apply {
                initCause(e)
            }
        }
        RcloneNative.initialize()
        isLoaded = true
        // Without a keyboard rclone would wait for the password forever (and its library turns
        // that into a panic), so it must be told not to ask and given the password first. An
        // environment variable does not reach rclone's own copy of the environment reliably.
        try {
            call("options/set", JSONObject().put("main", JSONObject().put("AskPassword", false)))
        } catch (e: RcloneException) {
            e.printStackTrace()
        }
        call("config/unlock", JSONObject().put("configPassword", configPassword))
        // The library does not read RCLONE_CONFIG itself (only rclone's command line does).
        call("config/setpath", JSONObject().put("path", configFile.path))
        call("matriarch/reloadconfig")
    }

    /** Calls an rc method and returns its JSON answer; an error answer throws. */
    fun call(method: String, params: JSONObject = JSONObject()): JSONObject {
        ensureLoaded()
        val result = RcloneNative.rpc(method.toByteArray(), params.toString().toByteArray())
            ?: throw RcloneException("Rclone returned nothing for $method")
        val text = String(result, Charsets.UTF_8)
        val newline = text.indexOf('\n')
        val status = text.substring(0, newline).toInt()
        val output = text.substring(newline + 1)
        val json = try {
            JSONObject(output.ifBlank { "{}" })
        } catch (e: org.json.JSONException) {
            throw RcloneException("Rclone gave an unreadable answer for $method: $output", status)
        }
        if (status != 200) {
            throw RcloneException(json.optString("error", output), status)
        }
        return json
    }

    /** Makes rclone read the config file again, after [RcloneConfig] has changed it. */
    fun reloadConfig() {
        if (isLoaded) {
            call("matriarch/reloadconfig")
        }
    }
}
