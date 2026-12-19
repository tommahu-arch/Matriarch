/*
 * Copyright (c) 2021 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.provider.sftp.client.Authentication
import me.zhanghai.android.files.provider.sftp.client.Authenticator
import me.zhanghai.android.files.provider.sftp.client.Authority
import me.zhanghai.android.files.provider.sftp.client.PublicKeyAuthentication
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.security.CredentialsLockedException
import me.zhanghai.android.files.security.SftpPassphrases
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

object SftpServerAuthenticator : Authenticator {
    private val transientServers = mutableSetOf<SftpServer>()

    override fun getAuthentication(authority: Authority): Authentication? {
        val transient = synchronized(transientServers) {
            transientServers.find { it.authority == authority }
        }
        val server = transient ?: Settings.STORAGES.valueCompat.find {
            it is SftpServer && it.authority == authority
        } as SftpServer?
        val authentication = server?.authentication ?: return null
        if (transient == null) {
            CredentialGate.ensureUnlocked()
        }
        if (authentication is PublicKeyAuthentication && authentication.privateKeyPassword == null &&
            SftpPassphrases.isAsking(server.id) && needsPassphrase(authentication)) {
            val passphrase = SftpPassphrases.ask(server.id, server.getDefaultName(application))
                ?: throw CredentialsLockedException()
            return PublicKeyAuthentication(authentication.privateKey, passphrase)
        }
        return authentication
    }

    /** A key without a passphrase is used as it is, whatever the server is set to. */
    private fun needsPassphrase(authentication: PublicKeyAuthentication): Boolean =
        PublicKeyAuthentication.validate(authentication.privateKey, null) != null

    /** Every use of a saved server's connection needs the fingerprint, when that is required. */
    override fun ensureAccess(authority: Authority) {
        val isTransient = synchronized(transientServers) {
            transientServers.any { it.authority == authority }
        }
        if (!isTransient && Settings.STORAGES.valueCompat.any {
                it is SftpServer && it.authority == authority
            }) {
            CredentialGate.ensureUnlocked()
        }
    }

    fun addTransientServer(server: SftpServer) {
        synchronized(transientServers) { transientServers += server }
    }

    fun removeTransientServer(server: SftpServer) {
        synchronized(transientServers) { transientServers -= server }
    }
}
