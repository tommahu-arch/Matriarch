/*
 * Copyright (c) 2022 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import me.zhanghai.android.files.provider.ftp.client.Authenticator
import me.zhanghai.android.files.provider.ftp.client.Authority
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

object FtpServerAuthenticator : Authenticator {
    private val transientServers = mutableSetOf<FtpServer>()

    override fun getPassword(authority: Authority): String? {
        val transient = synchronized(transientServers) {
            transientServers.find { it.authority == authority }
        }
        val server = transient ?: Settings.STORAGES.valueCompat.find {
            it is FtpServer && it.authority == authority
        } as FtpServer?
        if (server != null && transient == null) {
            CredentialGate.ensureUnlocked()
        }
        return server?.password
    }

    /** Every use of a saved server's connection needs the fingerprint, when that is required. */
    override fun ensureAccess(authority: Authority) {
        val isTransient = synchronized(transientServers) {
            transientServers.any { it.authority == authority }
        }
        if (!isTransient && Settings.STORAGES.valueCompat.any {
                it is FtpServer && it.authority == authority
            }) {
            CredentialGate.ensureUnlocked()
        }
    }

    fun addTransientServer(server: FtpServer) {
        synchronized(transientServers) { transientServers += server }
    }

    fun removeTransientServer(server: FtpServer) {
        synchronized(transientServers) { transientServers -= server }
    }
}
