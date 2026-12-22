/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 *
 * Termux support: Copyright (c) 2026 tommahu and Claude
 */

package me.zhanghai.android.files.terminal

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.packageManager
import me.zhanghai.android.files.util.showToast
import me.zhanghai.android.files.util.startActivitySafe

object Terminal {
    const val TERMUX_PACKAGE = "com.termux"
    const val TERMUX_RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"
    private const val TERMUX_RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
    private const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"

    fun isTermuxInstalled(): Boolean =
        try {
            packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

    fun hasTermuxPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, TERMUX_RUN_COMMAND_PERMISSION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Opens [path] in Termux: a new session with that working directory. Needs the RUN_COMMAND
     * permission (granted by the user) and `allow-external-apps = true` in Termux's
     * `~/.termux/termux.properties`.
     */
    fun open(path: String, context: Context) {
        if (!isTermuxInstalled()) {
            context.showToast(R.string.file_list_open_in_terminal_none)
            return
        }
        val intent = Intent()
            .setComponent(ComponentName(TERMUX_PACKAGE, TERMUX_RUN_COMMAND_SERVICE))
            .setAction("com.termux.RUN_COMMAND")
            .putExtra("com.termux.RUN_COMMAND_PATH", TERMUX_BASH)
            .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-l"))
            .putExtra("com.termux.RUN_COMMAND_WORKDIR", path)
            .putExtra("com.termux.RUN_COMMAND_BACKGROUND", false)
            .putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            // Termux refuses external commands until allow-external-apps is set.
            context.showToast(R.string.file_list_open_in_terminal_termux_failed)
            return
        }
        // Bring Termux to the front: the service only creates the session.
        packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE)?.let {
            context.startActivitySafe(it)
        }
    }
}
