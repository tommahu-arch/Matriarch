/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.RadioGroup
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.google.android.material.textfield.TextInputLayout
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.GenerateChecksumDialogBinding
import me.zhanghai.android.files.databinding.NameDialogNameIncludeBinding
import me.zhanghai.android.files.fileproperties.checksum.ChecksumFiles
import me.zhanghai.android.files.fileproperties.checksum.ChecksumInfo
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.show
import me.zhanghai.android.files.util.valueCompat

/**
 * Choose the algorithm and name of the checksum file. A single file only chooses the algorithm; the
 * name is then `<file name>.<extension>`. Anything else also edits the name, which defaults to
 * `<folder name>.<extension>`.
 */
class GenerateChecksumDialogFragment : FileNameDialogFragment() {
    private val args by args<Args>()

    override val binding: Binding
        get() = super.binding as Binding

    override val listener: Listener
        get() = super.listener as Listener

    private val isSingleFile: Boolean
        get() = args.files.size == 1 && args.files.single().attributes.isRegularFile

    private val checkedAlgorithm: ChecksumInfo.Algorithm
        get() = when (val checkedId = binding.algorithmGroup.checkedRadioButtonId) {
            R.id.crc32Radio -> ChecksumInfo.Algorithm.CRC32
            R.id.md5Radio -> ChecksumInfo.Algorithm.MD5
            R.id.sha1Radio -> ChecksumInfo.Algorithm.SHA1
            R.id.sha256Radio -> ChecksumInfo.Algorithm.SHA256
            R.id.sha512Radio -> ChecksumInfo.Algorithm.SHA512
            else -> throw AssertionError(checkedId)
        }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)

        binding.algorithmGroup.check(Settings.CHECKSUM_ALGORITHM.valueCompat)
        if (savedInstanceState == null) {
            val files = args.files
            val baseName = if (isSingleFile) {
                files.single().path.fileName.toString()
            } else {
                val parent = files.mapTo(mutableSetOf()) { it.path.parent }.singleOrNull()
                if (files.size == 1) {
                    files.single().path.fileName.toString()
                } else if (parent != null && parent.nameCount > 0) {
                    parent.fileName.toString()
                } else {
                    getString(R.string.checksum_generate_default_name)
                }
            }
            binding.nameEdit.setText(ChecksumFiles.withExtension(baseName, checkedAlgorithm))
        }
        binding.nameLayout.hint = getString(R.string.checksum_generate_name_hint)
        binding.nameEdit.isEnabled = !isSingleFile
        binding.algorithmGroup.setOnCheckedChangeListener { _, _ ->
            Settings.CHECKSUM_ALGORITHM.putValue(binding.algorithmGroup.checkedRadioButtonId)
            val name = binding.nameEdit.text.toString().trim()
            val baseName = if (isSingleFile) args.files.single().path.fileName.toString() else name
            binding.nameEdit.setText(ChecksumFiles.withExtension(baseName, checkedAlgorithm))
        }
        return dialog
    }

    @StringRes
    override val titleRes: Int = R.string.checksum_generate_title

    override fun onInflateBinding(inflater: LayoutInflater): NameDialogFragment.Binding =
        Binding.inflate(inflater)

    override fun onOk(name: String) {
        listener.generateChecksum(args.files, name, checkedAlgorithm)
    }

    companion object {
        fun show(files: FileItemSet, fragment: Fragment) {
            GenerateChecksumDialogFragment().putArgs(Args(files)).show(fragment)
        }
    }

    @Parcelize
    class Args(val files: FileItemSet) : ParcelableArgs

    protected class Binding private constructor(
        root: View,
        nameLayout: TextInputLayout,
        nameEdit: EditText,
        val algorithmGroup: RadioGroup
    ) : NameDialogFragment.Binding(root, nameLayout, nameEdit) {
        companion object {
            fun inflate(inflater: LayoutInflater): Binding {
                val binding = GenerateChecksumDialogBinding.inflate(inflater)
                val bindingRoot = binding.root
                val nameBinding = NameDialogNameIncludeBinding.bind(bindingRoot)
                return Binding(
                    bindingRoot, nameBinding.nameLayout, nameBinding.nameEdit,
                    binding.algorithmGroup
                )
            }
        }
    }

    interface Listener : FileNameDialogFragment.Listener {
        fun generateChecksum(files: FileItemSet, name: String, algorithm: ChecksumInfo.Algorithm)
    }
}
