/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.security

import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/**
 * Which SFTP servers ask for the private key's passphrase when they connect, instead of storing it,
 * and the passphrases given this session (kept in memory only, for half an hour of idleness).
 */
object SftpPassphrases {
    private const val KEEP_MILLIS = 30 * 60_000L

    private class Entry(val passphrase: String, var usedAt: Long)

    private val session = ConcurrentHashMap<Long, Entry>()

    fun isAsking(serverId: Long): Boolean =
        serverId.toString() in Settings.SFTP_ASK_PASSPHRASE.valueCompat

    fun setAsking(serverId: Long, asking: Boolean) {
        val ids = Settings.SFTP_ASK_PASSPHRASE.valueCompat
        val key = serverId.toString()
        if ((key in ids) != asking) {
            Settings.SFTP_ASK_PASSPHRASE.putValue(if (asking) ids + key else ids - key)
        }
        if (!asking) {
            session.remove(serverId)
        }
    }

    fun remember(serverId: Long, passphrase: String) {
        session[serverId] = Entry(passphrase, SystemClock.elapsedRealtime())
    }

    fun recall(serverId: Long): String? {
        val entry = session[serverId] ?: return null
        val now = SystemClock.elapsedRealtime()
        if (now - entry.usedAt > KEEP_MILLIS) {
            session.remove(serverId)
            return null
        }
        entry.usedAt = now
        return entry.passphrase
    }

    /** Asks on a background thread, once at a time; null if cancelled. */
    fun ask(serverId: Long, serverName: String): String? {
        synchronized(UserPrompt.lock) {
            recall(serverId)?.let { return it }
            val passphrase = UserPrompt.ask(PromptRequest.Passphrase(serverName)) as String?
            if (passphrase != null) {
                remember(serverId, passphrase)
            }
            return passphrase
        }
    }
}
