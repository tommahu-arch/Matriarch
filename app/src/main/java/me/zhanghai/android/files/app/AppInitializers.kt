/*
 * Copyright (c) 2020 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.app

import android.os.AsyncTask
import android.os.Build
import android.webkit.WebView
import jcifs.context.SingletonContext
import me.zhanghai.android.files.BuildConfig
import me.zhanghai.android.files.coil.initializeCoil
import me.zhanghai.android.files.dependencies.DependencyCheck
import me.zhanghai.android.files.security.migrateStoragesToSecureFile
import me.zhanghai.android.files.filejob.fileJobNotificationTemplate
import me.zhanghai.android.files.ftpserver.ftpServerServiceNotificationTemplate
import me.zhanghai.android.files.sftpserver.sftpServerServiceNotificationTemplate
import me.zhanghai.android.files.hiddenapi.HiddenApi
import me.zhanghai.android.files.provider.FileSystemProviders
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.storage.FtpServerAuthenticator
import me.zhanghai.android.files.storage.SftpServerAuthenticator
import me.zhanghai.android.files.storage.SmbServerAuthenticator
import me.zhanghai.android.files.storage.StorageVolumeListLiveData
import me.zhanghai.android.files.storage.PCloudAccount
import me.zhanghai.android.files.rclone.rcloneServiceNotificationTemplate
import me.zhanghai.android.files.storage.pCloudSignInNotificationTemplate
import me.zhanghai.android.files.storage.WebDavServerAuthenticator
import me.zhanghai.android.files.theme.custom.CustomThemeHelper
import me.zhanghai.android.files.trash.Trash
import me.zhanghai.android.files.util.valueCompat
import me.zhanghai.android.files.theme.night.NightModeHelper
import java.util.Properties
import me.zhanghai.android.files.provider.ftp.client.Client as FtpClient
import me.zhanghai.android.files.provider.sftp.client.Client as SftpClient
import me.zhanghai.android.files.provider.smb.client.Client as SmbClient
import me.zhanghai.android.files.provider.pcloud.PCloudClient
import me.zhanghai.android.files.provider.webdav.client.Client as WebDavClient

val appInitializers = listOf(
    ::disableHiddenApiChecks,
    ::initializeWebViewDebugging,
    ::initializeCoil,
    ::initializeFileSystemProviders,
    ::upgradeApp,
    ::migrateStoragesToSecureFile,
    ::initializeLiveDataObjects,
    ::initializeCustomTheme,
    ::initializeNightMode,
    ::createNotificationChannels,
    ::purgeExpiredTrash,
    ::protectRcloneConfig,
    ::sweepPCloudTempFiles,
    ::removeStaleJobNotifications,
    ::checkDependencies
)

private fun disableHiddenApiChecks() {
    HiddenApi.disableHiddenApiChecks()
}

private fun initializeWebViewDebugging() {
    if (BuildConfig.DEBUG) {
        WebView.setWebContentsDebuggingEnabled(true)
    }
}

private fun initializeFileSystemProviders() {
    FileSystemProviders.install()
    FileSystemProviders.overflowWatchEvents = true
    // SingletonContext.init() calls NameServiceClientImpl.initCache() which connects to network.
    AsyncTask.THREAD_POOL_EXECUTOR.execute {
        SingletonContext.init(
            Properties().apply {
                setProperty("jcifs.netbios.cachePolicy", "0")
                setProperty("jcifs.smb.client.maxVersion", "SMB1")
            }
        )
    }
    FtpClient.authenticator = FtpServerAuthenticator
    SftpClient.authenticator = SftpServerAuthenticator
    SmbClient.authenticator = SmbServerAuthenticator
    WebDavClient.authenticator = WebDavServerAuthenticator
    PCloudClient.tokenProvider = PCloudAccount::findToken
}

private fun initializeLiveDataObjects() {
    // Force initialization of LiveData objects so that it won't happen on a background thread.
    StorageVolumeListLiveData.value
    Settings.FILE_LIST_DEFAULT_DIRECTORY.value
}

private fun checkDependencies() {
    AsyncTask.THREAD_POOL_EXECUTOR.execute {
        try {
            DependencyCheck.checkIfStale()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

/**
 * File job notifications belong to jobs of this process, and none can be running at its start, so
 * any that are still shown were left by a process that was killed.
 */
private fun removeStaleJobNotifications() {
    try {
        val manager = me.zhanghai.android.files.app.notificationManager
        for (active in manager.activeNotifications) {
            if (active.notification.channelId == "file_job") {
                manager.cancel(active.tag, active.id)
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

/** Temporary files (pCloud uploads, local `.part` copies) left by a process that ended in the middle of a transfer. */
private fun sweepPCloudTempFiles() {
    Thread {
        try {
            me.zhanghai.android.files.provider.pcloud.PCloudTempFiles.sweep()
            me.zhanghai.android.files.provider.linux.PartFileJournal.sweep()
            me.zhanghai.android.files.provider.archive.archiver.ArchiveTempFiles.sweep()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }.start()
}

/** An rclone config that is still plain from an older version is encrypted and wiped at once. */
private fun protectRcloneConfig() {
    Thread {
        try {
            me.zhanghai.android.files.rclone.RcloneConfig.protectFile(create = false)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }.start()
}

private fun purgeExpiredTrash() {
    val days = Settings.TRASH_RETENTION_DAYS.valueCompat.toIntOrNull() ?: 0
    AsyncTask.THREAD_POOL_EXECUTOR.execute {
        try {
            Trash.purgeExpired(days)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

private fun initializeCustomTheme() {
    CustomThemeHelper.initialize(application)
}

private fun initializeNightMode() {
    NightModeHelper.initialize(application)
}

private fun createNotificationChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        notificationManager.createNotificationChannels(
            listOf(
                backgroundActivityStartNotificationTemplate.channelTemplate,
                fileJobNotificationTemplate.channelTemplate,
                ftpServerServiceNotificationTemplate.channelTemplate,
                sftpServerServiceNotificationTemplate.channelTemplate,
                pCloudSignInNotificationTemplate.channelTemplate,
                rcloneServiceNotificationTemplate.channelTemplate
            ).map { it.create(application) }
        )
    }
}
