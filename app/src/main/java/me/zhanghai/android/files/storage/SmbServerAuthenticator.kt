/*
 * Copyright (c) 2020 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import me.zhanghai.android.files.provider.smb.client.Authenticator
import me.zhanghai.android.files.provider.smb.client.Authority
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

object SmbServerAuthenticator : Authenticator {
    private val transientServers = mutableSetOf<SmbServer>()

    override fun getPassword(authority: Authority): String? {
        val transient = synchronized(transientServers) {
            transientServers.find { it.authority == authority }
        }
        val server = transient ?: Settings.STORAGES.valueCompat.find {
            it is SmbServer && it.authority == authority
        } as SmbServer?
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
                it is SmbServer && it.authority == authority
            }) {
            CredentialGate.ensureUnlocked()
        }
    }

    fun addTransientServer(server: SmbServer) {
        synchronized(transientServers) { transientServers += server }
    }

    fun removeTransientServer(server: SmbServer) {
        synchronized(transientServers) { transientServers -= server }
    }
}
