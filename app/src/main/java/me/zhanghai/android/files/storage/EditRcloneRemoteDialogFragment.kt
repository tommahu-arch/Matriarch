/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.EditRcloneRemoteDialogBinding
import me.zhanghai.android.files.rclone.RcloneConfigEditorActivity
import me.zhanghai.android.files.rclone.RcloneServers
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.startActivitySafe
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.finish
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.setTextWithSelection

class EditRcloneRemoteDialogFragment : AppCompatDialogFragment() {
    private val args by args<Args>()

    private lateinit var binding: EditRcloneRemoteDialogBinding

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(R.string.storage_edit_rclone_remote_title)
            .apply {
                binding = EditRcloneRemoteDialogBinding.inflate(context.layoutInflater)
                val remote = args.remote
                binding.nameLayout.placeholderText = remote.getDefaultName(context)
                if (savedInstanceState == null) {
                    binding.nameEdit.setTextWithSelection(remote.getName(context))
                    binding.pathEdit.setTextWithSelection(remote.remotePath)
                }
                binding.remoteText.text = remote.remoteName
                binding.editConfigButton.setOnClickListener {
                    // The editor opens at this remote's section.
                    startActivitySafe(
                        CredentialGate.protect(
                            RcloneConfigEditorActivity::class.createIntent()
                                .putExtra(RcloneConfigEditorActivity.EXTRA_REMOTE, remote.remoteName)
                        )
                    )
                    finish()
                }
                setView(binding.root)
            }
            .setPositiveButton(android.R.string.ok) { _, _ -> save() }
            .setNegativeButton(android.R.string.cancel) { dialog, _ -> dialog.cancel() }
            .setNeutralButton(R.string.remove) { _, _ -> remove() }
            .create()
            .apply {
                window!!.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
            }

    private fun save() {
        val customName = binding.nameEdit.text.toString()
            .takeIf { it.isNotEmpty() && it != binding.nameLayout.placeholderText }
        val remotePath = binding.pathEdit.text.toString().trim().trim('/')
        val remote = args.remote
        Storages.replace(
            RcloneRemote(
                remote.id, customName, remote.remoteName, remotePath, remote.port, remote.password
            )
        )
        // The server is restarted with the new folder on the next request.
        Thread { RcloneServers.stop(remote.id) }.start()
        finish()
    }

    private fun remove() {
        Storages.remove(args.remote)
        Thread { RcloneServers.stop(args.remote.id) }.start()
        finish()
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)

        finish()
    }

    @Parcelize
    class Args(val remote: RcloneRemote) : ParcelableArgs
}
