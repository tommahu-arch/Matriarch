/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import android.os.Bundle
import me.zhanghai.android.files.R
import me.zhanghai.android.files.ftpserver.FtpServerActivity
import me.zhanghai.android.files.ui.PreferenceFragmentCompat
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.startActivitySafe

/** The page behind "File servers": one entry per server, each with its own setup page. */
class FileServersPreferenceFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.file_servers)
        findPreference<androidx.preference.Preference>("file_servers_ftp")!!
            .setOnPreferenceClickListener {
                requireContext().startActivitySafe(FtpServerActivity::class.createIntent())
                true
            }
        findPreference<androidx.preference.Preference>("file_servers_sftp")!!
            .setOnPreferenceClickListener {
                requireContext().startActivitySafe(SftpServerActivity::class.createIntent())
                true
            }
    }
}
