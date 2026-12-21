/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.rclone.RcloneConfig
import me.zhanghai.android.files.rclone.RcloneConfigEditorActivity
import me.zhanghai.android.files.rclone.RcloneServers
import me.zhanghai.android.files.rclone.RcloneWizardActivity
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.finish
import me.zhanghai.android.files.util.startActivitySafe
import me.zhanghai.android.files.util.valueCompat
import java.io.IOException

/**
 * Lists the remotes of the rclone config: a tap adds one as a storage, and each row has buttons to
 * duplicate it (for another folder, or another account) and to delete it. Also makes a new remote,
 * edits the config as text and imports a config file.
 */
class AddRcloneRemoteDialogFragment : AppCompatDialogFragment() {
    /** Stands for the row "New remote…", which is row 0; the other rows are the remotes. */
    private val newRow = RcloneConfig.Remote("", "")

    private val rows = mutableListOf<RcloneConfig.Remote>()

    private lateinit var adapter: ArrayAdapter<RcloneConfig.Remote>

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        adapter = object : ArrayAdapter<RcloneConfig.Remote>(
            requireContext(), R.layout.rclone_remote_item, R.id.nameText, rows
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val remote = getItem(position)!!
                val nameText = view.findViewById<TextView>(R.id.nameText)
                val signInButton = view.findViewById<ImageButton>(R.id.signInButton)
                val editConfigButton = view.findViewById<ImageButton>(R.id.editConfigButton)
                val duplicateButton = view.findViewById<ImageButton>(R.id.duplicateButton)
                val deleteButton = view.findViewById<ImageButton>(R.id.deleteButton)
                if (remote === newRow) {
                    nameText.setText(R.string.rclone_wizard_new_remote)
                    signInButton.visibility = View.GONE
                    editConfigButton.visibility = View.GONE
                    duplicateButton.visibility = View.GONE
                    deleteButton.visibility = View.GONE
                } else {
                    val used = storagesUsing(remote.name).isNotEmpty()
                    nameText.text = buildString {
                        append(remote.name)
                        if (remote.type.isNotEmpty()) append(" (${remote.type})")
                        if (used) append(" · ").append(getString(R.string.rclone_remote_in_use))
                    }
                    signInButton.visibility = if (remote.type in OAUTH_TYPES) View.VISIBLE else View.GONE
                    signInButton.setOnClickListener { signIn(remote) }
                    editConfigButton.visibility = View.VISIBLE
                    duplicateButton.visibility = View.VISIBLE
                    editConfigButton.setOnClickListener { editConfig(remote) }
                    deleteButton.visibility = View.VISIBLE
                    duplicateButton.setOnClickListener { askDuplicate(remote) }
                    deleteButton.setOnClickListener { askDelete(remote) }
                }
                return view
            }
        }
        reload()
        val list = ListView(requireContext()).apply {
            adapter = this@AddRcloneRemoteDialogFragment.adapter
            setOnItemClickListener { _, _, position, _ ->
                val remote = rows[position]
                if (remote === newRow) {
                    startActivitySafe(
                        CredentialGate.protect(RcloneWizardActivity::class.createIntent())
                    )
                    finish()
                } else {
                    add(remote)
                }
            }
        }
        return MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(R.string.storage_add_storage_rclone)
            .setView(list)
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

    private fun reload() {
        rows.clear()
        rows += newRow
        rows += RcloneConfig.readRemotes()
        if (::adapter.isInitialized) {
            adapter.notifyDataSetChanged()
        }
    }

    private fun storagesUsing(remoteName: String): List<RcloneRemote> =
        Settings.STORAGES.valueCompat.filterIsInstance<RcloneRemote>()
            .filter { it.remoteName == remoteName }

    private fun add(remote: RcloneConfig.Remote) {
        Storages.addOrReplace(RcloneRemote(null, null, remote.name, ""))
        finish()
    }

    /**
     * Signs in again in the browser (rclone's `config reconnect`): for a remote imported without its token, or whose
     * token is no longer accepted.
     */
    private fun signIn(remote: RcloneConfig.Remote) {
        startActivitySafe(
            CredentialGate.protect(
                RcloneWizardActivity::class.createIntent()
                    .putExtra(RcloneWizardActivity.EXTRA_RECONNECT_NAME, remote.name)
            )
        )
        finish()
    }

    /** Opens the config editor at the remote's section. */
    private fun editConfig(remote: RcloneConfig.Remote) {
        startActivitySafe(
            CredentialGate.protect(
                RcloneConfigEditorActivity::class.createIntent()
                    .putExtra(RcloneConfigEditorActivity.EXTRA_REMOTE, remote.name)
            )
        )
        finish()
    }

    // Duplicate.

    private fun askDuplicate(remote: RcloneConfig.Remote) {
        val context = requireContext()
        val padding = (24 * resources.displayMetrics.density).toInt()
        val edit = EditText(context).apply {
            setSingleLine()
            hint = getString(R.string.rclone_remote_duplicate_name)
            setText(RcloneConfig.uniqueName(remote.name))
            setSelection(text.length)
        }
        // Another account needs its own sign-in, which only remotes with a token have.
        val signIn = CheckBox(context).apply {
            setText(R.string.rclone_remote_duplicate_signin)
            isChecked = RcloneConfig.hasToken(remote.name)
        }
        val hasToken = signIn.isChecked
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, 0)
            addView(edit)
            if (hasToken) {
                addView(signIn)
                addView(TextView(context).apply {
                    setText(R.string.rclone_remote_duplicate_signin_hint)
                    textSize = 12f
                })
            }
        }
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(getString(R.string.rclone_remote_duplicate_title_format, remote.name))
            .setView(box)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            // Kept open while the name is wrong.
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val newName = edit.text.toString().trim()
                if (!RcloneConfig.isValidName(newName)) {
                    edit.error = getString(R.string.rclone_remote_name_invalid)
                    return@setOnClickListener
                }
                if (RcloneConfig.exists(newName)) {
                    edit.error = getString(R.string.rclone_remote_name_taken)
                    return@setOnClickListener
                }
                val withoutToken = hasToken && signIn.isChecked
                try {
                    RcloneConfig.duplicate(remote.name, newName, withoutToken)
                } catch (e: IOException) {
                    Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                dialog.dismiss()
                if (withoutToken) {
                    // The copy has no sign-in yet; it is removed again if that fails or is cancelled.
                    startActivitySafe(
                        CredentialGate.protect(
                            RcloneWizardActivity::class.createIntent()
                                .putExtra(RcloneWizardActivity.EXTRA_RECONNECT_NAME, newName)
                                .putExtra(RcloneWizardActivity.EXTRA_DELETE_ON_FAILURE, true)
                        )
                    )
                    finish()
                } else {
                    reload()
                }
            }
        }
        dialog.show()
    }

    // Delete.

    private fun askDelete(remote: RcloneConfig.Remote) {
        val using = storagesUsing(remote.name)
        val message = if (using.isEmpty()) {
            getString(R.string.rclone_remote_delete_message)
        } else {
            getString(
                R.string.rclone_remote_delete_in_use_format,
                getString(R.string.rclone_remote_delete_message),
                using.joinToString { it.getName(requireContext()) }
            )
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.rclone_remote_delete_title_format, remote.name))
            .setMessage(message)
            .setPositiveButton(R.string.delete) { _, _ -> delete(remote, using) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun delete(remote: RcloneConfig.Remote, using: List<RcloneRemote>) {
        val context = requireContext().applicationContext
        for (storage in using) {
            Storages.remove(storage)
        }
        Thread {
            // The servers of these storages hold the remote open.
            using.forEach { RcloneServers.stop(it.id) }
            val error = try {
                RcloneConfig.delete(remote.name)
                null
            } catch (e: IOException) {
                e.message
            }
            activity?.runOnUiThread {
                if (error != null) {
                    Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                }
                reload()
            }
        }.start()
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)

        finish()
    }

    private companion object {
        /** Backends that sign in through the browser. */
        val OAUTH_TYPES = setOf(
            "drive", "dropbox", "onedrive", "box", "pcloud", "googlephotos", "gcs", "yandex", "hidrive",
            "jottacloud", "mailru", "pikpak", "premiumizeme", "putio", "sharefile", "zoho"
        )
    }
}
