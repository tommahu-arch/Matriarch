/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.AutoCompleteTextView
import android.widget.EditText
import androidx.annotation.StringRes
import androidx.core.view.isGone
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.CreateArchiveDialogBinding
import me.zhanghai.android.files.databinding.NameDialogNameIncludeBinding
import me.zhanghai.android.files.provider.archive.archiver.ArchiveCreateOptions
import me.zhanghai.android.files.provider.archive.archiver.ArchiveFormat
import me.zhanghai.android.files.provider.archive.archiver.ZipEncryption
import me.zhanghai.android.files.provider.archive.sevenzip.SevenZipArchiveReader
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.ui.UnfilteredArrayAdapter
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.setTextWithSelection
import me.zhanghai.android.files.util.show
import me.zhanghai.android.files.util.takeIfNotEmpty
import me.zhanghai.android.files.util.valueCompat

/**
 * Matriarch: the dialog offers the format, compression level and method, a password with its encryption (and file
 * name encryption for 7z), splitting into volumes and a check afterwards. The choices are remembered, the password
 * is not. Options 7-Zip provides are hidden on devices without its libraries.
 */
class CreateArchiveDialogFragment : FileNameDialogFragment() {
    private val args by args<Args>()

    override val binding: Binding
        get() = super.binding as Binding

    override val listener: Listener
        get() = super.listener as Listener

    private lateinit var formatField: Dropdown<ArchiveFormat>
    private lateinit var levelField: Dropdown<Int>
    private lateinit var methodField: Dropdown<String>
    private lateinit var encryptionField: Dropdown<ZipEncryption>

    private val hasSevenZip: Boolean
        get() = SevenZipArchiveReader.isAvailable

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)

        if (savedInstanceState == null) {
            val files = args.files
            var name: String? = null
            if (files.size == 1) {
                name = files.single().path.fileName.toString()
            } else {
                val parent = files.mapTo(mutableSetOf()) { it.path.parent }.singleOrNull()
                if (parent != null && parent.nameCount > 0) {
                    name = parent.fileName.toString()
                }
            }
            name?.let { binding.nameEdit.setTextWithSelection(it) }
        }

        val saved = ArchiveCreateOptions.parse(Settings.CREATE_ARCHIVE_OPTIONS.valueCompat)
        formatField = Dropdown(binding.formatEdit) { onFormatChanged() }
        levelField = Dropdown(binding.levelEdit) {}
        methodField = Dropdown(binding.methodEdit) {}
        encryptionField = Dropdown(binding.encryptionEdit) {}
        formatField.setItems(
            ArchiveFormat.values().map { "." + it.extension to it }, saved.format
        )
        encryptionField.setItems(
            listOf(
                getString(R.string.file_create_archive_encryption_aes256) to ZipEncryption.AES256,
                getString(R.string.file_create_archive_encryption_aes128) to ZipEncryption.AES128,
                getString(R.string.file_create_archive_encryption_zipcrypto) to ZipEncryption.ZIP_CRYPTO
            ), saved.encryption
        )
        binding.solidSwitch.isChecked = saved.solid
        binding.encryptNamesSwitch.isChecked = saved.encryptNames
        binding.verifySwitch.isChecked = saved.verify
        if (saved.volumeSize > 0) {
            binding.volumeEdit.setText((saved.volumeSize / MEGABYTE).coerceAtLeast(1).toString())
        }
        binding.passwordEdit.doAfterTextChanged { updateVisibility() }
        binding.volumeEdit.doAfterTextChanged { binding.volumeLayout.error = null }
        onFormatChanged(saved.level, saved.method)
        return dialog
    }

    private fun levelItems(format: ArchiveFormat): List<Pair<String, Int>> = buildList {
        if (format.supportsStore) {
            this += getString(R.string.file_create_archive_level_store) to 0
        }
        this += getString(R.string.file_create_archive_level_fastest) to 1
        this += getString(R.string.file_create_archive_level_fast) to 3
        this += getString(R.string.file_create_archive_level_normal) to 5
        this += getString(R.string.file_create_archive_level_maximum) to 7
        this += getString(R.string.file_create_archive_level_ultra) to 9
    }

    private fun onFormatChanged(level: Int? = null, method: String? = null) {
        val format = formatField.value ?: ArchiveFormat.ZIP
        val previousLevel = level ?: levelField.value ?: 5
        val items = levelItems(format)
        levelField.setItems(items, items.minByOrNull { Math.abs(it.second - previousLevel) }!!.second)
        val methods = format.methods
        methodField.setItems(
            listOf(getString(R.string.file_create_archive_method_default) to "") + methods.map { it to it },
            method?.takeIf { it in methods } ?: ""
        )
        updateVisibility()
    }

    private fun updateVisibility() {
        val format = formatField.value ?: ArchiveFormat.ZIP
        val fancy = hasSevenZip
        val hasPassword = !binding.passwordEdit.text.isNullOrEmpty()
        // libarchive makes the tar formats (with levels), and zip with a password; 7-Zip does the rest.
        binding.levelLayout.isGone = !fancy && format.isSevenZipFormat
        binding.methodLayout.isGone = !fancy || format.methods.isEmpty()
        binding.solidSwitch.isGone = !fancy || !format.supportsSolid
        binding.passwordLayout.isGone = !format.supportsPassword || (!fancy && format != ArchiveFormat.ZIP)
        binding.encryptionLayout.isGone = !fancy || format != ArchiveFormat.ZIP || !hasPassword
        binding.encryptNamesSwitch.isGone = !fancy || !format.supportsNameEncryption || !hasPassword
        binding.verifySwitch.isGone = !fancy
    }

    @StringRes
    override val titleRes: Int = R.string.file_create_archive_title

    override fun onInflateBinding(inflater: LayoutInflater): NameDialogFragment.Binding =
        Binding.inflate(inflater)

    override val name: String
        get() = "${super.name}.${(formatField.value ?: ArchiveFormat.ZIP).extension}"

    /** The volume size in bytes, 0 for none, or null when the field holds something that is not a size. */
    private fun volumeSize(): Long? {
        val text = binding.volumeEdit.text.toString().trim()
        if (text.isEmpty()) {
            return 0
        }
        val megabytes = text.toLongOrNull()?.takeIf { it >= 1 } ?: return null
        return megabytes * MEGABYTE
    }

    override fun isNameValid(name: String): Boolean {
        if (!super.isNameValid(name)) {
            return false
        }
        if (volumeSize() == null) {
            binding.volumeLayout.error = getString(R.string.file_create_archive_volume_error)
            return false
        }
        return true
    }

    override fun onOk(name: String) {
        val format = formatField.value ?: ArchiveFormat.ZIP
        val password = if (format.supportsPassword && binding.passwordLayout.visibility == View.VISIBLE) {
            binding.passwordEdit.text!!.toString().takeIfNotEmpty()
        } else {
            null
        }
        val options = ArchiveCreateOptions(
            format = format,
            level = levelField.value ?: 5,
            method = methodField.value.orEmpty(),
            solid = binding.solidSwitch.isChecked,
            password = password,
            encryption = encryptionField.value ?: ZipEncryption.AES256,
            encryptNames = binding.encryptNamesSwitch.isChecked,
            volumeSize = volumeSize() ?: 0,
            verify = binding.verifySwitch.isChecked
        )
        Settings.CREATE_ARCHIVE_OPTIONS.putValue(options.serialize())
        listener.archive(args.files, name, options)
    }

    /** A drop-down list of labelled values. */
    private class Dropdown<T>(private val edit: AutoCompleteTextView, private val onChanged: () -> Unit) {
        private var items = emptyList<Pair<String, T>>()

        init {
            edit.setOnItemClickListener { _, _, _, _ -> onChanged() }
        }

        val value: T?
            get() = items.firstOrNull { it.first == edit.text.toString() }?.second

        fun setItems(newItems: List<Pair<String, T>>, selected: T?) {
            items = newItems
            edit.setAdapter(
                UnfilteredArrayAdapter(edit.context, R.layout.dropdown_item, objects = newItems.map { it.first })
            )
            val label = newItems.firstOrNull { it.second == selected }?.first ?: newItems.firstOrNull()?.first
            edit.setText(label, false)
        }
    }

    companion object {
        private const val MEGABYTE = 1024L * 1024L

        fun show(files: FileItemSet, fragment: Fragment) {
            CreateArchiveDialogFragment().putArgs(Args(files)).show(fragment)
        }
    }

    @Parcelize
    class Args(val files: FileItemSet) : ParcelableArgs

    protected class Binding private constructor(
        root: View,
        nameLayout: TextInputLayout,
        nameEdit: EditText,
        val formatEdit: AutoCompleteTextView,
        val levelLayout: TextInputLayout,
        val levelEdit: AutoCompleteTextView,
        val methodLayout: TextInputLayout,
        val methodEdit: AutoCompleteTextView,
        val solidSwitch: MaterialSwitch,
        val passwordLayout: TextInputLayout,
        val passwordEdit: TextInputEditText,
        val encryptionLayout: TextInputLayout,
        val encryptionEdit: AutoCompleteTextView,
        val encryptNamesSwitch: MaterialSwitch,
        val volumeLayout: TextInputLayout,
        val volumeEdit: TextInputEditText,
        val verifySwitch: MaterialSwitch
    ) : NameDialogFragment.Binding(root, nameLayout, nameEdit) {
        companion object {
            fun inflate(inflater: LayoutInflater): Binding {
                val binding = CreateArchiveDialogBinding.inflate(inflater)
                val bindingRoot = binding.root
                val nameBinding = NameDialogNameIncludeBinding.bind(bindingRoot)
                return Binding(
                    bindingRoot, nameBinding.nameLayout, nameBinding.nameEdit, binding.formatEdit,
                    binding.levelLayout, binding.levelEdit, binding.methodLayout, binding.methodEdit,
                    binding.solidSwitch, binding.passwordLayout, binding.passwordEdit,
                    binding.encryptionLayout, binding.encryptionEdit, binding.encryptNamesSwitch,
                    binding.volumeLayout, binding.volumeEdit, binding.verifySwitch
                )
            }
        }
    }

    interface Listener : FileNameDialogFragment.Listener {
        fun archive(files: FileItemSet, name: String, options: ArchiveCreateOptions)
    }
}
