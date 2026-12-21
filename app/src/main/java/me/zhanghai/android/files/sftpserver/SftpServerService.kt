/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.annotation.WorkerThread
import androidx.core.content.ContextCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import me.zhanghai.android.files.R
import me.zhanghai.android.files.compat.mainExecutorCompat
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.WakeWifiLock
import me.zhanghai.android.files.util.showToast
import me.zhanghai.android.files.util.valueCompat
import java.util.concurrent.Executors

class SftpServerService : Service() {
    private var state = State.STOPPED
        set(value) {
            field = value
            _stateLiveData.value = value
        }

    private lateinit var wakeWifiLock: WakeWifiLock

    private lateinit var notification: SftpServerNotification

    private val executorService = Executors.newSingleThreadExecutor()

    private var server: SftpServer? = null

    override fun onCreate() {
        super.onCreate()

        wakeWifiLock = WakeWifiLock(SftpServerService::class.java.simpleName)
        notification = SftpServerNotification(this)
        executeStart()
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        super.onDestroy()

        executeStop()
        executorService.shutdown()
    }

    private fun executeStart() {
        if (state == State.STARTING || state == State.RUNNING) {
            return
        }
        wakeWifiLock.isAcquired = true
        notification.startForeground()
        state = State.STARTING
        executorService.execute { doStart() }
    }

    private fun onStartError(exception: Exception) {
        state = State.STOPPED
        showToast(exception.message ?: exception.toString())
        notification.stopForeground()
        wakeWifiLock.isAcquired = false
        stopSelf()
    }

    private fun executeStop() {
        if (state == State.STOPPING || state == State.STOPPED) {
            return
        }
        state = State.STOPPING
        executorService.execute { doStop() }
        notification.stopForeground()
        wakeWifiLock.isAcquired = false
    }

    @WorkerThread
    private fun postState(state: State) {
        mainExecutorCompat.execute { this.state = state }
    }

    @WorkerThread
    private fun doStart() {
        if (server != null) {
            return
        }
        // The password and the host keys are encrypted with the key that the fingerprint releases.
        try {
            me.zhanghai.android.files.security.CredentialGate.ensureUnlocked()
        } catch (e: Exception) {
            mainExecutorCompat.execute { onStartError(e) }
            return
        }
        val username = Settings.SFTP_SERVER_USERNAME.valueCompat
        val password = Settings.SFTP_SERVER_PASSWORD.valueCompat
        val authorizedKeys = SftpAuthorizedKeys.parse(Settings.SFTP_SERVER_AUTHORIZED_KEYS.valueCompat)
        if (password.isEmpty() && authorizedKeys.keys.isEmpty()) {
            mainExecutorCompat.execute {
                onStartError(IllegalStateException(getString(R.string.sftp_server_no_login)))
            }
            return
        }
        val port = Settings.SFTP_SERVER_PORT.valueCompat
        val homeDirectory = Settings.SFTP_SERVER_HOME_DIRECTORY.valueCompat
        val writable = Settings.SFTP_SERVER_WRITABLE.valueCompat
        val server = SftpServer(
            username, password, authorizedKeys.keys, port, homeDirectory, writable,
            SftpHostKeys.loadOrCreate(this)
        )
        this.server = server
        try {
            server.start()
        } catch (e: Exception) {
            e.printStackTrace()
            this.server = null
            mainExecutorCompat.execute { onStartError(e) }
            return
        }
        postState(State.RUNNING)
    }

    @WorkerThread
    private fun doStop() {
        val server = server ?: return
        server.stop()
        this.server = null
        postState(State.STOPPED)
    }

    companion object {
        private val _stateLiveData = MutableLiveData(State.STOPPED)
        val stateLiveData: LiveData<State>
            get() = _stateLiveData

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context, Intent(context, SftpServerService::class.java)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SftpServerService::class.java))
        }

        fun toggle(context: Context) {
            when (val state = _stateLiveData.valueCompat) {
                State.STARTING, State.STOPPING -> {}
                State.RUNNING -> stop(context)
                State.STOPPED -> start(context)
                else -> throw AssertionError(state)
            }
        }
    }

    enum class State {
        STARTING,
        RUNNING,
        STOPPING,
        STOPPED
    }
}
