/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import android.content.Context
import android.text.InputType
import android.util.AttributeSet
import androidx.preference.EditTextPreference
import me.zhanghai.android.files.R

/** The multi-line list of authorized public keys, summarised by how many keys it holds. */
class SftpAuthorizedKeysPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : EditTextPreference(context, attrs) {
    init {
        setOnBindEditTextListener {
            it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            it.minLines = 4
            it.maxLines = 12
            it.setHorizontallyScrolling(false)
        }
        summaryProvider = SummaryProvider<SftpAuthorizedKeysPreference> { preference ->
            val result = SftpAuthorizedKeys.parse(preference.text.orEmpty())
            val context = preference.context
            when {
                result.keys.isEmpty() && result.ignoredLines == 0 ->
                    context.getString(R.string.sftp_server_authorized_keys_summary_none)
                result.ignoredLines == 0 ->
                    context.getString(R.string.sftp_server_authorized_keys_summary_format, result.keys.size)
                else -> context.getString(
                    R.string.sftp_server_authorized_keys_summary_invalid_format, result.keys.size,
                    result.ignoredLines
                )
            }
        }
    }
}
