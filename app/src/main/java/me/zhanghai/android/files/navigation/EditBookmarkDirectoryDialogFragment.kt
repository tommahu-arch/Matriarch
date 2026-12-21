/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import android.app.Dialog
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java8.nio.file.Path
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.compat.getDrawableCompat
import me.zhanghai.android.files.databinding.EditBookmarkDirectoryDialogBinding
import me.zhanghai.android.files.filelist.FileListActivity
import me.zhanghai.android.files.filelist.toPathOrNull
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.ParcelableState
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.finish
import me.zhanghai.android.files.util.getColorByAttr
import me.zhanghai.android.files.util.getState
import me.zhanghai.android.files.util.launchSafe
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.putState
import me.zhanghai.android.files.util.setTextWithSelection

class EditBookmarkDirectoryDialogFragment : AppCompatDialogFragment() {
    private val openPathLauncher =
        registerForActivityResult(FileListActivity.OpenDirectoryContract(), ::onOpenPathResult)

    private val pickIconLauncher =
        registerForActivityResult(BookmarkIconPickerActivity.Contract(), ::onPickIconResult)

    private val args by args<Args>()

    private var icon: String? = null

    private lateinit var binding: EditBookmarkDirectoryDialogBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val state = savedInstanceState?.getState<State>()
        icon = if (state != null) state.icon else args.bookmarkDirectory.icon
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(R.string.navigation_edit_bookmark_directory_title)
            .apply {
                binding = EditBookmarkDirectoryDialogBinding.inflate(context.layoutInflater)
                val bookmarkDirectory = args.bookmarkDirectory
                binding.nameLayout.placeholderText = bookmarkDirectory.defaultName
                if (savedInstanceState == null) {
                    binding.nameEdit.setTextWithSelection(bookmarkDirectory.name)
                }
                if (savedInstanceState == null) {
                    binding.pathEdit.setTextWithSelection(bookmarkDirectory.path.toUserFriendlyString())
                }
                binding.pathLayout.setEndIconOnClickListener { onEditPath() }
                binding.pathEdit.doAfterTextChanged { binding.pathLayout.error = null }
                updateIcon()
                if (args.pathOnly) {
                    // Opened from the drawer's gear: only the folder is configured here.
                    binding.nameLayout.visibility = android.view.View.GONE
                    binding.iconLayout.visibility = android.view.View.GONE
                }
                binding.iconLayout.setOnClickListener { pickIconLauncher.launchSafe(Unit, this@EditBookmarkDirectoryDialogFragment) }
                setView(binding.root)
            }
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel) { dialog, _ -> dialog.cancel() }
            .apply {
                if (!args.pathOnly) {
                    setNeutralButton(R.string.remove) { _, _ -> remove() }
                }
            }
            .create()
            .apply {
                window!!.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
                // Not through setPositiveButton(), which would close the dialog on an invalid path.
                setOnShowListener {
                    getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { save() }
                }
            }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putState(State(icon))
    }

    private fun onEditPath() {
        openPathLauncher.launchSafe(
            binding.pathEdit.text.toString().trim().toPathOrNull() ?: args.bookmarkDirectory.path, this
        )
    }

    private fun onOpenPathResult(result: Path?) {
        result ?: return
        binding.pathEdit.setTextWithSelection(result.toUserFriendlyString())
    }

    private fun onPickIconResult(result: String?) {
        result ?: return
        discardIfNew(icon)
        icon = result.ifEmpty { null }
        updateIcon()
    }

    private fun updateIcon() {
        val context = requireContext()
        // The default is what the drawer shows for a bookmark without an icon of its own.
        val defaultIconRes =
            if (ScreenshotDirectory.isScreenshotDirectory(args.bookmarkDirectory.path)) {
                R.drawable.screenshot_icon_white_24dp
            } else {
                R.drawable.directory_icon_white_24dp
            }
        val drawable = BookmarkIcons.load(context, icon) ?: context.getDrawableCompat(defaultIconRes)
        binding.iconImage.setImageDrawable(drawable)
        binding.iconImage.imageTintList = if (BookmarkIcons.isTinted(icon)) {
            ColorStateList.valueOf(context.getColorByAttr(androidx.appcompat.R.attr.colorControlNormal))
        } else {
            null
        }
    }

    // An image file imported for this dialog is not kept unless the bookmark is saved.
    private fun discardIfNew(spec: String?) {
        if (spec != args.bookmarkDirectory.icon) {
            BookmarkIcons.release(requireContext(), spec, args.bookmarkDirectory.id)
        }
    }

    private fun save() {
        val customName = if (args.pathOnly) {
            args.bookmarkDirectory.customName
        } else {
            binding.nameEdit.text.toString()
                .takeIf { it.isNotEmpty() && it != binding.nameLayout.placeholderText }
        }
        val text = binding.pathEdit.text.toString().trim()
        val path = text.toPathOrNull()
        if (text.isEmpty() || path == null) {
            binding.pathLayout.error = getString(
                if (text.isEmpty()) R.string.file_list_path_error_empty else R.string.file_list_path_error_invalid
            )
            return
        }
        val bookmarkDirectory = args.bookmarkDirectory.copy(customName = customName, path = path)
        BookmarkDirectories.replace(bookmarkDirectory)
        if (icon != args.bookmarkDirectory.icon) {
            BookmarkDirectories.setIcon(bookmarkDirectory.id, icon)
        }
        finish()
    }

    private fun remove() {
        BookmarkDirectories.remove(args.bookmarkDirectory)
        finish()
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)

        discardIfNew(icon)
        finish()
    }

    @Parcelize
    class Args(
        val bookmarkDirectory: BookmarkDirectory,
        /** Only the path can be changed (the drawer's gear); name and icon have their own dialog. */
        val pathOnly: Boolean = false
    ) : ParcelableArgs

    @Parcelize
    private class State(var icon: String?) : ParcelableState
}
