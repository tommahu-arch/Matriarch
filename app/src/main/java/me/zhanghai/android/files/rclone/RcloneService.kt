/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.NotificationIds
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.util.NotificationChannelTemplate
import me.zhanghai.android.files.util.NotificationTemplate

val rcloneServiceNotificationTemplate =
    NotificationTemplate(
        NotificationChannelTemplate(
            "rclone",
            R.string.notification_channel_rclone_name,
            NotificationManagerCompat.IMPORTANCE_LOW,
            descriptionRes = R.string.notification_channel_rclone_description,
            showBadge = false
        ),
        colorRes = R.color.color_primary,
        smallIcon = R.drawable.notification_icon,
        contentTitleRes = R.string.rclone_service_title,
        ongoing = true,
        onlyAlertOnce = true,
        category = NotificationCompat.CATEGORY_SERVICE,
        priority = NotificationCompat.PRIORITY_LOW
    )

/**
 * Keeps the process alive while rclone serves remotes, and stops the servers after
 * [IDLE_TIMEOUT_MILLIS] without any request.
 */
class RcloneService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    private val idleCheck = object : Runnable {
        override fun run() {
            if (RcloneServers.isHeld) {
                handler.postDelayed(this, CHECK_INTERVAL_MILLIS)
            } else if (RcloneServers.runningCount == 0
                || RcloneServers.idleMillis > IDLE_TIMEOUT_MILLIS) {
                stopSelf()
            } else {
                handler.postDelayed(this, CHECK_INTERVAL_MILLIS)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        instance = this
        ServiceCompat.startForeground(
            this, NotificationIds.RCLONE, createNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        )
        handler.postDelayed(idleCheck, CHECK_INTERVAL_MILLIS)
    }

    private fun createNotification() =
        rcloneServiceNotificationTemplate.createBuilder(this)
            .setContentText(
                resources.getQuantityString(
                    R.plurals.rclone_service_text, RcloneServers.runningCount,
                    RcloneServers.runningCount
                )
            )
            .addAction(
                0, getString(R.string.rclone_service_stop),
                PendingIntent.getService(
                    this, 0, Intent(this, RcloneService::class.java).setAction(ACTION_STOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(idleCheck)
        if (instance === this) {
            instance = null
        }
        // Off the main thread: stopping a server can take a moment.
        Thread { RcloneServers.stopAll() }.start()

        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? = null

    companion object {
        private const val ACTION_STOP = "me.zhanghai.android.files.rclone.STOP"
        private const val CHECK_INTERVAL_MILLIS = 60_000L
        private const val IDLE_TIMEOUT_MILLIS = 15 * 60_000L

        private var instance: RcloneService? = null

        /** Refreshes the count in the notification. */
        fun update() {
            val service = instance ?: return
            Handler(Looper.getMainLooper()).post {
                NotificationManagerCompat.from(application)
                    .notify(NotificationIds.RCLONE, service.createNotification())
            }
        }
    }
}
