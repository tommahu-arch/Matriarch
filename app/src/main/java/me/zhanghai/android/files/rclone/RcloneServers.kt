/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.storage.RcloneRemote
import org.json.JSONObject

/**
 * The WebDAV servers that rclone runs on 127.0.0.1, one per [RcloneRemote], started when the
 * remote is first used and stopped when nothing used them for a while ([RcloneService]).
 */
object RcloneServers {
    const val USERNAME = "rclone"

    private class Running(val serveId: String, val key: String)

    private val running = mutableMapOf<Long, Running>()

    @Volatile
    private var lastActivity = SystemClock.elapsedRealtime()

    @Volatile
    private var holds = 0

    /** Keeps [RcloneService] alive without servers, e.g. while the user signs in in the browser. */
    fun hold() {
        synchronized(this) { holds++ }
        lastActivity = SystemClock.elapsedRealtime()
        startService()
    }

    fun release() {
        synchronized(this) { if (holds > 0) holds-- }
    }

    val isHeld: Boolean
        get() = holds > 0

    val runningCount: Int
        @Synchronized get() = running.size

    val idleMillis: Long
        get() = SystemClock.elapsedRealtime() - lastActivity

    /** Called before every request to the remote, so it has to be cheap once it is running. */
    @Synchronized
    fun ensureRunning(remote: RcloneRemote) {
        lastActivity = SystemClock.elapsedRealtime()
        val key = "${remote.fs}|${remote.port}|${remote.password}"
        val existing = running[remote.id]
        if (existing?.key == key) {
            return
        }
        if (existing != null) {
            stop(remote.id)
        }
        Rclone.ensureLoaded()
        startService()
        val answer = Rclone.call(
            "serve/start",
            JSONObject()
                .put("type", "webdav")
                .put("fs", remote.fs)
                .put("addr", "127.0.0.1:${remote.port}")
                .put("user", USERNAME)
                .put("pass", remote.password)
                // Writes and random reads need a local cache to work with most remotes.
                .put("vfs_cache_mode", "writes")
        )
        running[remote.id] = Running(answer.getString("id"), key)
        RcloneService.update()
    }

    @Synchronized
    fun stop(remoteId: Long) {
        val server = running.remove(remoteId) ?: return
        try {
            Rclone.call("serve/stop", JSONObject().put("id", server.serveId))
        } catch (e: RcloneException) {
            e.printStackTrace()
        }
        RcloneService.update()
    }

    @Synchronized
    fun stopAll() {
        if (running.isEmpty()) {
            return
        }
        running.clear()
        try {
            Rclone.call("serve/stopall")
        } catch (e: RcloneException) {
            e.printStackTrace()
        }
    }

    private fun startService() {
        try {
            ContextCompat.startForegroundService(
                application, Intent(application, RcloneService::class.java)
            )
        } catch (e: Exception) {
            // Not allowed from the background; the servers still work while the process lives.
            e.printStackTrace()
        }
    }
}
