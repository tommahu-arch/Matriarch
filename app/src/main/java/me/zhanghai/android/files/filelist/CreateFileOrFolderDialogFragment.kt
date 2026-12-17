/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.RadioGroup
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.google.android.material.textfield.TextInputLayout
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.CreateFileOrFolderDialogBinding
import me.zhanghai.android.files.databinding.NameDialogNameIncludeBinding
import me.zhanghai.android.files.util.show

/** The [+] button's dialog: a name, and a choice between a folder (default) and a file. */
class CreateFileOrFolderDialogFragment : FileNameDialogFragment() {
    override val binding: Binding
        get() = super.binding as Binding

    override val listener: Listener
        get() = super.listener as Listener

    @StringRes
    override val titleRes: Int = R.string.file_create_title

    override fun onInflateBinding(inflater: LayoutInflater): NameDialogFragment.Binding =
        Binding.inflate(inflater)

    override fun onStart() {
        super.onStart()

        (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE)
            .setText(R.string.file_create_button)
    }

    override fun onOk(name: String) {
        if (binding.typeGroup.checkedRadioButtonId == R.id.fileRadio) {
            listener.createFile(name)
        } else {
            listener.createDirectory(name)
        }
    }

    companion object {
        fun show(fragment: Fragment) {
            CreateFileOrFolderDialogFragment().show(fragment)
        }
    }

    protected class Binding private constructor(
        root: View,
        nameLayout: TextInputLayout,
        nameEdit: EditText,
        val typeGroup: RadioGroup
    ) : NameDialogFragment.Binding(root, nameLayout, nameEdit) {
        companion object {
            fun inflate(inflater: LayoutInflater): Binding {
                val binding = CreateFileOrFolderDialogBinding.inflate(inflater)
                val bindingRoot = binding.root
                val nameBinding = NameDialogNameIncludeBinding.bind(bindingRoot)
                return Binding(
                    bindingRoot, nameBinding.nameLayout, nameBinding.nameEdit, binding.typeGroup
                )
            }
        }
    }

    interface Listener : CreateFileDialogFragment.Listener, CreateDirectoryDialogFragment.Listener
}
