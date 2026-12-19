/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.associations

import android.app.Dialog
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.EditFileAssociationDialogBinding
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.guessFromExtensionBuiltIn
import me.zhanghai.android.files.file.iconRes
import me.zhanghai.android.files.navigation.BookmarkIconPickerActivity
import me.zhanghai.android.files.navigation.BookmarkIcons
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.ParcelableState
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.getColorByAttr
import me.zhanghai.android.files.util.getState
import me.zhanghai.android.files.util.launchSafe
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.putState
import me.zhanghai.android.files.util.setTextWithSelection

/** Adds, edits or removes one file association rule. */
class EditFileAssociationDialogFragment : AppCompatDialogFragment() {
    private val pickIconLauncher =
        registerForActivityResult(BookmarkIconPickerActivity.FileTypesContract(), ::onPickIconResult)

    private val args by args<Args>()

    private var icon: String? = null
    private var app: String? = null

    private lateinit var binding: EditFileAssociationDialogBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val state = savedInstanceState?.getState<State>()
        icon = if (state != null) state.icon else args.icon
        app = if (state != null) state.app else args.app
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(R.string.file_associations_edit_title)
            .apply {
                binding = EditFileAssociationDialogBinding.inflate(context.layoutInflater)
                if (savedInstanceState == null) {
                    binding.extensionsEdit.setTextWithSelection(args.extensions)
                    binding.mimeEdit.setTextWithSelection(args.mimeType.orEmpty())
                }
                binding.extensionsEdit.doAfterTextChanged {
                    binding.extensionsLayout.error = null
                    updateIcon()
                }
                binding.mimeEdit.doAfterTextChanged { binding.mimeLayout.error = null }
                binding.iconLayout.setOnClickListener {
                    pickIconLauncher.launchSafe(Unit, this@EditFileAssociationDialogFragment)
                }
                binding.appLayout.setOnClickListener { chooseApp() }
                updateIcon()
                updateApp()
                setView(binding.root)
            }
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel) { dialog, _ -> dialog.cancel() }
            .apply {
                if (args.index >= 0) {
                    setNeutralButton(R.string.remove) { _, _ -> remove() }
                }
            }
            .create()
            .apply {
                window!!.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
                // Not through setPositiveButton(), which would close the dialog on an invalid rule.
                setOnShowListener {
                    getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { save() }
                }
            }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putState(State(icon, app))
    }

    private fun onPickIconResult(result: String?) {
        result ?: return
        discardIfNew(icon)
        icon = result.ifEmpty { null }
        updateIcon()
    }

    private fun updateIcon() {
        val context = requireContext()
        val custom = icon?.let { FileAssociations.loadIcon(context, it) }
        if (custom != null) {
            binding.iconImage.setImageDrawable(custom)
        } else {
            val extension = FileAssociations.parseExtensions(binding.extensionsEdit.text.toString())
                .firstOrNull()
            binding.iconImage.setImageResource(
                (if (extension != null) MimeType.guessFromExtensionBuiltIn(extension) else MimeType.GENERIC)
                    .iconRes
            )
        }
        binding.iconImage.imageTintList = null
    }

    private fun updateApp() {
        binding.appText.text = app?.let { FileAssociationsActivity.appLabel(requireContext(), it) }
            ?: getString(R.string.file_associations_app_ask)
    }

    private class Choice(val packageName: String?, val label: String)

    private fun chooseApp() {
        val context = requireContext()
        val packageManager = context.packageManager
        val extension = FileAssociations.parseExtensions(binding.extensionsEdit.text.toString())
            .firstOrNull()
        val typed = binding.mimeEdit.text.toString().trim()
        val mimeType = typed.takeIf { FileAssociations.isValidMimeType(it) }
            ?: extension?.let { MimeType.guessFromExtensionBuiltIn(it) }
                ?.takeIf { it != MimeType.GENERIC }?.value
            ?: MimeType.ANY.value
        // Most viewers declare the content and file schemes, so an intent without a URI misses them.
        val name = "sample.${extension ?: "bin"}"
        val sampleUris = listOf(Uri.parse("content://sample/$name"), Uri.fromFile(java.io.File("/sample/$name")))
        val apps = sampleUris
            .flatMap {
                packageManager.queryIntentActivities(
                    Intent(Intent.ACTION_VIEW).setDataAndType(it, mimeType), 0
                )
            }
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { Choice(it, FileAssociationsActivity.appLabel(context, it)) }
            .sortedBy { it.label.lowercase() }
        val choices = listOf(Choice(null, getString(R.string.file_associations_app_ask))) + apps
        val adapter = object : ArrayAdapter<Choice>(
            context, android.R.layout.simple_list_item_1, choices
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent) as TextView
                val choice = getItem(position)!!
                view.text = choice.label
                val icon = choice.packageName?.let {
                    try {
                        packageManager.getApplicationIcon(it)
                    } catch (e: Exception) {
                        null
                    }
                }
                // App icons come in any size; all are drawn at 40 dp, and "Ask" gets a blank of the same size
                // so that the names line up.
                val size = (40 * resources.displayMetrics.density).toInt()
                val sized = (icon ?: android.graphics.drawable.ColorDrawable(0)).mutate()
                sized.setBounds(0, 0, size, size)
                view.setCompoundDrawablesRelative(sized, null, null, null)
                view.compoundDrawablePadding = (16 * resources.displayMetrics.density).toInt()
                return view
            }
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.file_associations_app_choose_title)
            .setAdapter(adapter) { _, which ->
                app = choices[which].packageName
                updateApp()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // An image file imported for this dialog is not kept unless the rule is saved.
    private fun discardIfNew(spec: String?) {
        if (spec != args.icon) {
            BookmarkIcons.release(requireContext(), spec, -1)
        }
    }

    private fun save() {
        val extensions = FileAssociations.parseExtensions(binding.extensionsEdit.text.toString())
        if (extensions.isEmpty()) {
            binding.extensionsLayout.error = getString(R.string.file_associations_error_extensions_empty)
            return
        }
        val rules = FileAssociations.all().toMutableList()
        val used = extensions.firstOrNull { extension ->
            rules.withIndex().any { (index, rule) -> index != args.index && extension in rule.extensions }
        }
        if (used != null) {
            binding.extensionsLayout.error = getString(R.string.file_associations_error_extension_used, used)
            return
        }
        val mimeType = binding.mimeEdit.text.toString().trim().ifEmpty { null }
        if (mimeType != null && !FileAssociations.isValidMimeType(mimeType)) {
            binding.mimeLayout.error = getString(R.string.file_associations_error_mime_invalid)
            return
        }
        val rule = FileAssociation(extensions, icon, mimeType, app)
        val oldIcon = rules.getOrNull(args.index)?.icon
        if (args.index in rules.indices) rules[args.index] = rule else rules += rule
        FileAssociations.save(rules)
        if (oldIcon != icon) {
            BookmarkIcons.release(requireContext(), oldIcon, -1)
        }
        dismiss()
    }

    private fun remove() {
        val rules = FileAssociations.all().toMutableList()
        val removed = rules.getOrNull(args.index) ?: return
        rules.removeAt(args.index)
        FileAssociations.save(rules)
        BookmarkIcons.release(requireContext(), removed.icon, -1)
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)

        discardIfNew(icon)
    }

    @Parcelize
    class Args(
        val index: Int,
        val extensions: String,
        val icon: String?,
        val mimeType: String?,
        val app: String?
    ) : ParcelableArgs

    @Parcelize
    private class State(var icon: String?, var app: String?) : ParcelableState
}
