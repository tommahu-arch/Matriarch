/*
 * Copyright (c) 2026 tommahu and Claude
 *
 * This file is part of Matriarch and is licensed under the GPL-3.0.
 */

package me.zhanghai.android.files.navigation

import android.app.Dialog
import android.content.DialogInterface
import android.content.Intent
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
import me.zhanghai.android.files.util.startActivitySafe
import me.zhanghai.android.files.util.valueCompat

/**
 * What a long press on a storage in the drawer opens (owner request 2026-12-21): the icon for every
 * storage, the name for removable storage (a server or device storage is renamed in its own
 * settings, reached from here), and the place in the drawer's list.
 */
class StorageAppearanceDialogFragment : AppCompatDialogFragment() {
    private val pickIconLauncher =
        registerForActivityResult(BookmarkIconPickerActivity.Contract(), ::onPickIconResult)

    private val args by args<Args>()

    private var icon: String? = null
    private var nameCleared = false

    private lateinit var binding: StorageAppearanceDialogBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val state = savedInstanceState?.getState<State>()
        icon = if (state != null) state.icon else Settings.BOOKMARK_ICONS.valueCompat[args.key]
        nameCleared = state?.nameCleared ?: false
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(args.title)
            .apply {
                binding = StorageAppearanceDialogBinding.inflate(context.layoutInflater)
                if (args.isVolume) {
                    binding.nameLayout.placeholderText = args.defaultName
                    if (savedInstanceState == null) {
                        binding.nameEdit.setTextWithSelection(
                            Settings.STORAGE_NAMES.valueCompat[args.key] ?: ""
                        )
                    }
                } else {
                    binding.nameLayout.visibility = android.view.View.GONE
                }
                updateIcon()
                binding.iconLayout.setOnClickListener {
                    pickIconLauncher.launchSafe(Unit, this@StorageAppearanceDialogFragment)
                }
                binding.moveUpButton.setOnClickListener { moveStorageEntry(args.key, -1) }
                binding.moveDownButton.setOnClickListener { moveStorageEntry(args.key, 1) }
                binding.resetButton.setOnClickListener {
                    discardIfNew(icon)
                    icon = null
                    nameCleared = true
                    binding.nameEdit.setText("")
                    updateIcon()
                }
                setView(binding.root)
            }
            .setPositiveButton(android.R.string.ok) { _, _ -> save() }
            .setNegativeButton(android.R.string.cancel) { dialog, _ -> dialog.cancel() }
            .apply {
                args.editIntent?.let {
                    setNeutralButton(R.string.storage_appearance_edit_settings) { _, _ ->
                        discardIfNew(icon)
                        requireContext().startActivitySafe(it)
                        finish()
                    }
                }
            }
            .create()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putState(State(icon, nameCleared))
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
        if (args.isVolume) {
            val name = binding.nameEdit.text.toString().trim()
            val names = Settings.STORAGE_NAMES.valueCompat.toMutableMap()
            if (name.isEmpty() || name == args.defaultName) names.remove(args.key)
            else names[args.key] = name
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
        /** [me.zhanghai.android.files.storage.Storage.id] or the key of a removable volume. */
        val key: Long,
        val isVolume: Boolean,
        val title: String,
        val defaultName: String,
        val defaultIconRes: Int,
        /** Opens the storage's own settings, null for removable storage. */
        val editIntent: Intent?
    ) : ParcelableArgs

    @Parcelize
    private class State(var icon: String?, var nameCleared: Boolean) : ParcelableState
}
