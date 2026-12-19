/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.NotificationIds
import me.zhanghai.android.files.util.NotificationChannelTemplate
import me.zhanghai.android.files.util.NotificationTemplate

val pCloudSignInNotificationTemplate =
    NotificationTemplate(
        NotificationChannelTemplate(
            "pcloud_sign_in",
            R.string.notification_channel_pcloud_sign_in_name,
            NotificationManagerCompat.IMPORTANCE_LOW,
            descriptionRes = R.string.notification_channel_pcloud_sign_in_description,
            showBadge = false
        ),
        colorRes = R.color.color_primary,
        smallIcon = R.drawable.notification_icon,
        contentTitleRes = R.string.storage_pcloud_signing_in,
        ongoing = true,
        onlyAlertOnce = true,
        category = NotificationCompat.CATEGORY_PROGRESS,
        priority = NotificationCompat.PRIORITY_LOW
    )

/**
 * Keeps Matriarch running while the browser signs in to pCloud. Some devices (Samsung's freezer)
 * freeze a backgrounded app within seconds and close its sockets, so that the browser's return to
 * the loopback address of [PCloudSignIn] is refused. The sign-in stops this service when done.
 */
class PCloudSignInService : Service() {
    override fun onCreate() {
        super.onCreate()

        val notification = pCloudSignInNotificationTemplate.createBuilder(this).build()
        ServiceCompat.startForeground(
            this, NotificationIds.PCLOUD_SIGN_IN, notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        )
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY
}
