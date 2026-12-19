/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.RadioButton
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
import me.zhanghai.android.files.util.getResourceIdByAttr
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

    private val algorithms = ChecksumInfo.Algorithm.enabled()

    private fun radioId(algorithm: ChecksumInfo.Algorithm): Int = RADIO_ID_BASE + algorithm.ordinal

    private val checkedAlgorithm: ChecksumInfo.Algorithm
        get() = algorithms.first { radioId(it) == binding.algorithmGroup.checkedRadioButtonId }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)

        // Only the algorithms chosen in the settings are offered.
        algorithms.forEach { algorithm ->
            binding.algorithmGroup.addView(
                RadioButton(binding.algorithmGroup.context).apply {
                    id = radioId(algorithm)
                    setText(algorithm.nameRes)
                    minHeight = resources.getDimensionPixelSize(
                        R.dimen.dense_single_line_list_item_height
                    )
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                    setTextAppearance(
                        binding.root.context.getResourceIdByAttr(android.R.attr.textAppearanceListItem)
                    )
                },
                RadioGroup.LayoutParams(
                    RadioGroup.LayoutParams.MATCH_PARENT, RadioGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val saved = ChecksumInfo.Algorithm.entries
            .firstOrNull { it.name == Settings.CHECKSUM_ALGORITHM.valueCompat }
        binding.algorithmGroup.check(radioId(saved?.takeIf { it in algorithms } ?: algorithms.first()))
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
            Settings.CHECKSUM_ALGORITHM.putValue(checkedAlgorithm.name)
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
        private const val RADIO_ID_BASE = 0x4D415400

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
