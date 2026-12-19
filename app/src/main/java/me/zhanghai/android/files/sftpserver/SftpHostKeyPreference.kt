/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import android.content.Context
import android.util.AttributeSet
import androidx.preference.Preference
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.clipboardManager
import me.zhanghai.android.files.util.copyText

/** Shows the SHA-256 fingerprints of the host keys, for comparing with what a client displays. */
class SftpHostKeyPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : Preference(context, attrs) {
    private var text: String? = null

    init {
        isPersistent = false
        refresh()
    }

    fun refresh() {
        val context = context.applicationContext
        Thread {
            val fingerprints = try {
                SftpHostKeys.fingerprints(context)
            } catch (e: Exception) {
                null
            }
            text = fingerprints?.joinToString("\n")
            mainHandler.post {
                summary = text ?: context.getString(R.string.sftp_server_host_key_summary_none)
            }
        }.start()
    }

    override fun onClick() {
        val text = text ?: return
        clipboardManager.copyText(text, context)
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
}
