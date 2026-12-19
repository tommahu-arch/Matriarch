/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import android.content.Context
import android.util.AttributeSet
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import androidx.lifecycle.Observer
import androidx.preference.SwitchPreferenceCompat
import me.zhanghai.android.files.R

class SftpServerStatePreference : SwitchPreferenceCompat {
    private val observer = Observer<SftpServerService.State> { onStateChanged(it) }

    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context, attrs: AttributeSet?, @AttrRes defStyleAttr: Int) : super(
        context, attrs, defStyleAttr
    )

    constructor(
        context: Context,
        attrs: AttributeSet?,
        @AttrRes defStyleAttr: Int,
        @StyleRes defStyleRes: Int
    ) : super(context, attrs, defStyleAttr, defStyleRes)

    init {
        isPersistent = false
    }

    override fun onAttached() {
        super.onAttached()

        SftpServerService.stateLiveData.observeForever(observer)
    }

    override fun onDetached() {
        super.onDetached()

        SftpServerService.stateLiveData.removeObserver(observer)
    }

    private fun onStateChanged(state: SftpServerService.State) {
        val summaryRes = when (state) {
            SftpServerService.State.STARTING -> R.string.ftp_server_state_summary_starting
            SftpServerService.State.RUNNING -> R.string.ftp_server_state_summary_running
            SftpServerService.State.STOPPING -> R.string.ftp_server_state_summary_stopping
            SftpServerService.State.STOPPED -> R.string.ftp_server_state_summary_stopped
        }
        summary = context.getString(summaryRes)
        isChecked = state == SftpServerService.State.STARTING
            || state == SftpServerService.State.RUNNING
        isEnabled = !(state == SftpServerService.State.STARTING
            || state == SftpServerService.State.STOPPING)
    }

    override fun onClick() {
        SftpServerService.toggle(context)
    }
}
