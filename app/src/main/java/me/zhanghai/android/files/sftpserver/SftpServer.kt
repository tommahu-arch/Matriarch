/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.MessageDigest
import java.security.PublicKey
import java8.nio.file.Path
import org.apache.sshd.common.config.keys.KeyUtils
import me.zhanghai.android.files.app.application
import org.apache.sshd.common.keyprovider.KeyPairProvider
import org.apache.sshd.common.util.io.PathUtils
import org.apache.sshd.mina.MinaServiceFactoryFactory
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.auth.password.PasswordAuthenticator
import org.apache.sshd.server.auth.pubkey.PublickeyAuthenticator

/**
 * An SFTP server (SSH File Transfer Protocol) over the app's file system providers. Logs in with
 * a password, with an authorized public key, or with either; there is no anonymous login and no
 * shell.
 */
class SftpServer(
    private val username: String,
    private val password: String,
    private val authorizedKeys: List<PublicKey>,
    private val port: Int,
    private val homeDirectory: Path,
    private val writable: Boolean,
    private val hostKeys: List<KeyPair>
) {
    private var server: SshServer? = null

    @Throws(Exception::class)
    fun start() {
        // SSHD asks for a home folder while it is set up; Android has none, and we never use it.
        PathUtils.setUserHomeFolderResolver { java.nio.file.Paths.get(application.filesDir.absolutePath) }
        val server = SshServer.setUpDefaultServer()
        // MINA is already used by the FTP server and, unlike the default NIO.2 service, also exists
        // on the oldest Android versions we support.
        server.ioServiceFactoryFactory = MinaServiceFactoryFactory()
        server.port = port
        server.keyPairProvider = KeyPairProvider.wrap(hostKeys)
        server.passwordAuthenticator = PasswordAuthenticator { user, given, _ ->
            val ok = password.isNotEmpty() && sameText(user, username) && sameText(given, password)
            if (!ok) {
                slowDown()
            }
            ok
        }
        server.publickeyAuthenticator = PublickeyAuthenticator { user, key, _ ->
            val ok = sameText(user, username) && authorizedKeys.any { KeyUtils.compareKeys(it, key) }
            if (!ok) {
                slowDown()
            }
            ok
        }
        server.subsystemFactories = listOf(SftpSubsystemFactory(homeDirectory, writable))
        server.start()
        this.server = server
    }

    fun stop() {
        val server = server ?: return
        this.server = null
        try {
            server.stop(true)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Compares without stopping at the first difference.
    private fun sameText(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(StandardCharsets.UTF_8), b.toByteArray(StandardCharsets.UTF_8))

    // A refused login costs a second, which makes guessing passwords slow.
    private fun slowDown() {
        try {
            Thread.sleep(1000)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}
