/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import android.content.Context
import android.util.AttributeSet
import androidx.preference.Preference
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.showToast

/** Deletes the host keys after a question; the server makes new ones when it next starts. */
class SftpHostKeyRegeneratePreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : Preference(context, attrs) {
    init {
        isPersistent = false
    }

    override fun onClick() {
        MaterialAlertDialogBuilder(context)
            .setMessage(R.string.sftp_server_host_key_regenerate_message)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                SftpHostKeys.delete(context)
                preferenceManager
                    ?.findPreference<SftpHostKeyPreference>(
                        context.getString(R.string.pref_key_sftp_server_host_key)
                    )
                    ?.refresh()
                context.showToast(R.string.sftp_server_host_key_regenerate_done)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
