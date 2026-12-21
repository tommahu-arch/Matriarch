/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import androidx.appcompat.app.AppCompatDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.rclone.RcloneConfig
import me.zhanghai.android.files.rclone.RcloneConfigEditorActivity
import me.zhanghai.android.files.rclone.RcloneWizardActivity
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.finish
import me.zhanghai.android.files.util.startActivitySafe

/**
 * Lists the remotes of the imported rclone config, and imports a config file; a tap on a remote
 * adds it as a storage (its name and folder can be changed by editing it).
 */
class AddRcloneRemoteDialogFragment : AppCompatDialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val remotes = RcloneConfig.readRemotes()
        return MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(R.string.storage_add_storage_rclone)
            .apply {
                // The first entry makes a new remote; the others add one that exists.
                setItems(
                    (listOf(getString(R.string.rclone_wizard_new_remote)) +
                        remotes.map { if (it.type.isEmpty()) it.name else "${it.name} (${it.type})" })
                        .toTypedArray()
                ) { _, which ->
                    if (which == 0) {
                        startActivitySafe(
                            CredentialGate.protect(RcloneWizardActivity::class.createIntent())
                        )
                        finish()
                    } else {
                        add(remotes[which - 1])
                    }
                }
            }
            .setPositiveButton(R.string.storage_add_rclone_edit) { _, _ ->
                startActivitySafe(
                    CredentialGate.protect(
                        RcloneConfigEditorActivity::class.createIntent()
                    )
                )
                finish()
            }
            .setNeutralButton(R.string.storage_add_rclone_import) { _, _ ->
                (requireActivity() as AddRcloneRemoteDialogActivity).launchImport()
            }
            .setNegativeButton(android.R.string.cancel) { dialog, _ -> dialog.cancel() }
            .create()
    }

    private fun add(remote: RcloneConfig.Remote) {
        Storages.addOrReplace(RcloneRemote(null, null, remote.name, ""))
        finish()
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)

        finish()
    }
}
