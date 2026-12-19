/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import java.security.PublicKey
import org.apache.sshd.common.config.keys.AuthorizedKeyEntry
import org.apache.sshd.common.config.keys.PublicKeyEntryResolver

/** The public keys of the "Authorized keys" setting: one OpenSSH public key per line. */
object SftpAuthorizedKeys {
    class Result(val keys: List<PublicKey>, val ignoredLines: Int)

    fun parse(text: String): Result {
        val keys = mutableListOf<PublicKey>()
        var ignored = 0
        for (line in text.lineSequence().map { it.trim() }) {
            if (line.isEmpty() || line.startsWith("#")) {
                continue
            }
            val key = try {
                val entry = AuthorizedKeyEntry.parseAuthorizedKeyEntry(line)
                // Options such as command= or from= would restrict a key; we cannot honour them, so such
                // a line is refused rather than accepted without its restrictions.
                if (entry == null || entry.loginOptions.isNotEmpty()) {
                    null
                } else {
                    entry.resolvePublicKey(null, PublicKeyEntryResolver.IGNORING)
                }
            } catch (e: Exception) {
                null
            }
            if (key != null) {
                keys += key
            } else {
                ignored++
            }
        }
        return Result(keys, ignored)
    }
}
