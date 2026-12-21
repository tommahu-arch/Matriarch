/*
 * Copyright (c) 2026 tommahu and Claude
 *
 * This file is part of Matriarch and is licensed under the GPL-3.0.
 */

package me.zhanghai.android.files.navigation

import android.app.Dialog
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.os.Bundle
import androidx.appcompat.app.AppCompatDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.compat.getDrawableCompat
import me.zhanghai.android.files.databinding.StorageAppearanceDialogBinding
import me.zhanghai.android.files.settings.Settings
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
import me.zhanghai.android.files.util.valueCompat

/**
 * The pencil on a drawer row (owner request 2026-12-21): the label and icon of a storage, an SD
 * card or a bookmark. Storages and cards keep the label in [Settings.STORAGE_NAMES] (it wins over
 * the name from the storage's own settings), a bookmark in its own custom name.
 */
class StorageAppearanceDialogFragment : AppCompatDialogFragment() {
    private val pickIconLauncher =
        registerForActivityResult(BookmarkIconPickerActivity.Contract(), ::onPickIconResult)

    private val args by args<Args>()

    private var icon: String? = null

    private lateinit var binding: StorageAppearanceDialogBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val state = savedInstanceState?.getState<State>()
        icon = if (state != null) state.icon else Settings.BOOKMARK_ICONS.valueCompat[args.key]
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(args.title)
            .apply {
                binding = StorageAppearanceDialogBinding.inflate(context.layoutInflater)
                binding.nameLayout.placeholderText = args.defaultName
                if (savedInstanceState == null) {
                    binding.nameEdit.setTextWithSelection(args.currentName ?: "")
                }
                updateIcon()
                binding.iconLayout.setOnClickListener {
                    pickIconLauncher.launchSafe(Unit, this@StorageAppearanceDialogFragment)
                }
                binding.resetButton.setOnClickListener {
                    discardIfNew(icon)
                    icon = null
                    binding.nameEdit.setText("")
                    updateIcon()
                }
                setView(binding.root)
            }
            .setPositiveButton(android.R.string.ok) { _, _ -> save() }
            .setNegativeButton(android.R.string.cancel) { dialog, _ -> dialog.cancel() }
            .create()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putState(State(icon))
    }

    private fun onPickIconResult(result: String?) {
        result ?: return
        discardIfNew(icon)
        icon = result.ifEmpty { null }
        updateIcon()
    }

    private fun updateIcon() {
        val context = requireContext()
        val drawable = BookmarkIcons.load(context, icon) ?: context.getDrawableCompat(args.defaultIconRes)
        binding.iconImage.setImageDrawable(drawable)
        binding.iconImage.imageTintList = if (BookmarkIcons.isTinted(icon)) {
            ColorStateList.valueOf(context.getColorByAttr(androidx.appcompat.R.attr.colorControlNormal))
        } else {
            null
        }
    }

    // An image file imported for this dialog is not kept unless it is saved.
    private fun discardIfNew(spec: String?) {
        if (spec != Settings.BOOKMARK_ICONS.valueCompat[args.key]) {
            BookmarkIcons.release(requireContext(), spec, args.key)
        }
    }

    private fun save() {
        if (icon != Settings.BOOKMARK_ICONS.valueCompat[args.key]) {
            BookmarkDirectories.setIcon(args.key, icon)
        }
        val name = binding.nameEdit.text.toString().trim()
            .takeIf { it.isNotEmpty() && it != args.defaultName }
        val bookmark = args.bookmark
        if (bookmark != null) {
            if (name != bookmark.customName) {
                BookmarkDirectories.replace(bookmark.copy(customName = name))
            }
        } else {
            val names = Settings.STORAGE_NAMES.valueCompat.toMutableMap()
            if (name == null) names.remove(args.key) else names[args.key] = name
            if (names != Settings.STORAGE_NAMES.valueCompat) {
                Settings.STORAGE_NAMES.putValue(names)
            }
        }
        finish()
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)

        discardIfNew(icon)
        finish()
    }

    @Parcelize
    class Args(
        /** The storage's id, the removable volume's key or the bookmark's id. */
        val key: Long,
        val title: String,
        /** What the row is called without a label of ours. */
        val defaultName: String,
        val currentName: String?,
        val defaultIconRes: Int,
        /** Set for a bookmark, whose name is part of it. */
        val bookmark: BookmarkDirectory?
    ) : ParcelableArgs

    @Parcelize
    private class State(var icon: String?) : ParcelableState
}
