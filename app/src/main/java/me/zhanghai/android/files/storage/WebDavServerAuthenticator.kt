/*
 * Copyright (c) 2024 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import me.zhanghai.android.files.provider.webdav.client.Authentication
import me.zhanghai.android.files.provider.webdav.client.Authenticator
import me.zhanghai.android.files.provider.webdav.client.PasswordAuthentication
import me.zhanghai.android.files.rclone.RcloneServers
import me.zhanghai.android.files.provider.webdav.client.Authority
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

object WebDavServerAuthenticator : Authenticator {
    private val transientServers = mutableSetOf<WebDavServer>()

    override fun prepare(authority: Authority) {
        RcloneRemote.find(authority)?.let {
            CredentialGate.ensureUnlocked()
            RcloneServers.ensureRunning(it)
        }
    }

    override fun getAuthentication(authority: Authority): Authentication? {
        RcloneRemote.find(authority)?.let {
            CredentialGate.ensureUnlocked()
            // Starts rclone's server for the remote if it is not running; throws an IOException.
            RcloneServers.ensureRunning(it)
            return PasswordAuthentication(it.password)
        }
        val transient = synchronized(transientServers) {
            transientServers.find { it.authority == authority }
        }
        val server = transient ?: Settings.STORAGES.valueCompat.find {
            it is WebDavServer && it.authority == authority
        } as WebDavServer?
        if (server != null && transient == null) {
            CredentialGate.ensureUnlocked()
        }
        return server?.authentication
    }

    fun addTransientServer(server: WebDavServer) {
        synchronized(transientServers) { transientServers += server }
    }

    fun removeTransientServer(server: WebDavServer) {
        synchronized(transientServers) { transientServers -= server }
    }
}
