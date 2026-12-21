/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filejob.FileJobService

/**
 * The Exit item of the drawer and the back press at the top of the file list: asks first, then
 * closes every screen and ends the process, which also stops rclone and the file servers.
 */
object ExitHelper {
    private var dialog: AlertDialog? = null

    fun confirm(activity: Activity) {
        if (dialog?.isShowing == true) {
            return
        }
        val jobs = FileJobService.runningJobCount
        val message = StringBuilder(activity.getString(R.string.exit_message))
        if (jobs > 0) {
            message.append("\n\n").append(
                activity.resources.getQuantityString(R.plurals.exit_running_jobs_format, jobs, jobs)
            )
        }
        dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.exit_title)
            .setMessage(message)
            .setPositiveButton(if (jobs > 0) R.string.exit_anyway else R.string.exit_confirm) { _, _ ->
                exit(activity)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun exit(activity: Activity) {
        // A killed process cannot take down notifications it posted itself.
        try {
            me.zhanghai.android.files.app.notificationManager.cancelAll()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        activity.finishAndRemoveTask()
        // A short moment for settings that are still being written when the screens stop.
        Handler(Looper.getMainLooper()).postDelayed({ Process.killProcess(Process.myPid()) }, 500)
    }
}
