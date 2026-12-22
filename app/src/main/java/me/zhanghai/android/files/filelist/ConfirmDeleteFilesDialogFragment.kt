/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.ConfirmDeleteFilesDialogBinding
import me.zhanghai.android.files.file.MimeTypeIcon
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.trash.Trash
import me.zhanghai.android.files.util.getDimensionPixelSize
import me.zhanghai.android.files.util.valueCompat
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.getQuantityString
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.show

/**
 * Asks before deleting. The files are listed, and "Permanent deletion" decides between the trash (the
 * default, so that they can be recovered) and deleting for good.
 */
class ConfirmDeleteFilesDialogFragment : AppCompatDialogFragment() {
    private val args by args<Args>()

    private val listener: Listener
        get() = requireParentFragment() as Listener

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val files = args.files
        val message = if (files.size == 1) {
            val file = files.single()
            val messageRes = if (file.attributesNoFollowLinks.isDirectory) {
                R.string.file_delete_message_directory_format
            } else {
                R.string.file_delete_message_file_format
            }
            getString(messageRes, file.name)
        } else {
            val allDirectories = files.all { it.attributesNoFollowLinks.isDirectory }
            val allFiles = files.none { it.attributesNoFollowLinks.isDirectory }
            val messageRes = when {
                allDirectories -> R.plurals.file_delete_message_multiple_directories_format
                allFiles -> R.plurals.file_delete_message_multiple_files_format
                else -> R.plurals.file_delete_message_multiple_mixed_format
            }
            getQuantityString(messageRes, files.size, files.size)
        }
        val canTrash = files.all { Trash.canTrash(it.path) }
        val binding = ConfirmDeleteFilesDialogBinding.inflate(
            LayoutInflater.from(requireContext())
        )
        binding.messageText.text = message
        val items = files.toList()
        binding.fileList.adapter = object : ArrayAdapter<Any>(
            requireContext(), R.layout.confirm_delete_files_dialog_item, items
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: LayoutInflater.from(context)
                    .inflate(R.layout.confirm_delete_files_dialog_item, parent, false)
                val file = items[position]
                val isDirectory = file.attributesNoFollowLinks.isDirectory
                (view as TextView).apply {
                    text = file.name
                    val iconRes = if (isDirectory) {
                        MimeTypeIcon.DIRECTORY.resourceId
                    } else {
                        MimeTypeIcon.GENERIC.resourceId
                    }
                    setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
                }
                return view
            }
        }
        // The list grows with the files up to a limit, and scrolls beyond it.
        val rowHeight = requireContext().getDimensionPixelSize(R.dimen.delete_dialog_row_height)
        val maxRows = 5
        binding.fileList.layoutParams = binding.fileList.layoutParams.apply {
            height = rowHeight * items.size.coerceAtMost(maxRows) +
                if (items.size > maxRows) rowHeight / 2 else 0
        }
        val permanentCheckBox = binding.permanentCheckBox
        if (args.permanent) {
            permanentCheckBox.isChecked = true
        }
        if (!canTrash) {
            permanentCheckBox.isChecked = true
            permanentCheckBox.isEnabled = false
        }
        val dialog = MaterialAlertDialogBuilder(requireContext(), theme)
            .setView(binding.root)
            .setPositiveButton(R.string.trash_move_button) { _, _ ->
                listener.deleteFiles(files, permanentCheckBox.isChecked)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        fun update() {
            val permanent = permanentCheckBox.isChecked
            binding.hintText.text = when {
                !canTrash -> getString(R.string.trash_unavailable_hint)
                permanent -> getString(R.string.trash_permanent_hint)
                else -> trashHint()
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setText(
                if (permanent) R.string.trash_delete_button else R.string.trash_move_button
            )
        }
        permanentCheckBox.setOnCheckedChangeListener { _, _ -> update() }
        dialog.setOnShowListener { update() }
        return dialog
    }

    private fun trashHint(): String {
        val days = Settings.TRASH_RETENTION_DAYS.valueCompat.toIntOrNull() ?: 0
        return if (days > 0) {
            getQuantityString(R.plurals.trash_move_hint_days_format, days, days)
        } else {
            getString(R.string.trash_move_hint)
        }
    }

    companion object {
        fun show(files: FileItemSet, fragment: Fragment, permanent: Boolean = false) {
            ConfirmDeleteFilesDialogFragment().putArgs(Args(files, permanent)).show(fragment)
        }
    }

    @Parcelize
    class Args(val files: FileItemSet, val permanent: Boolean = false) : ParcelableArgs

    interface Listener {
        fun deleteFiles(files: FileItemSet, permanent: Boolean)
    }
}
