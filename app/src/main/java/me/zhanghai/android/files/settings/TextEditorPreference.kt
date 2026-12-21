/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.util.AttributeSet
import androidx.preference.Preference
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.associations.FileAssociationsActivity
import me.zhanghai.android.files.associations.TextEditor
import me.zhanghai.android.files.util.valueCompat

/** Picks the app that opens text files: automatic (QuickEdit if installed) or any app that handles text. */
class TextEditorPreference : Preference {
    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(
        context, attrs, defStyleAttr
    )

    init {
        isPersistent = false
        updateSummary()
    }

    private fun updateSummary() {
        val chosen = Settings.TEXT_EDITOR.valueCompat
        summary = if (chosen.isNotEmpty() && TextEditor.isInstalled(context, chosen)) {
            FileAssociationsActivity.appLabel(context, chosen)
        } else {
            val found = TextEditor.effective(context)
            if (found != null) {
                context.getString(
                    R.string.settings_text_editor_automatic, FileAssociationsActivity.appLabel(context, found)
                )
            } else {
                context.getString(R.string.settings_text_editor_none)
            }
        }
    }

    override fun onClick() {
        val apps = TextEditor.candidates(context)
            .map { it to FileAssociationsActivity.appLabel(context, it) }
            .sortedBy { it.second.lowercase() }
        val packages = listOf("") + apps.map { it.first }
        val labels = listOf(context.getString(R.string.settings_text_editor_automatic_choice)) +
            apps.map { it.second }
        val current = packages.indexOf(Settings.TEXT_EDITOR.valueCompat).coerceAtLeast(0)
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.settings_text_editor_choose_title)
            .setSingleChoiceItems(labels.toTypedArray(), current) { dialog, which ->
                Settings.TEXT_EDITOR.putValue(packages[which])
                updateSummary()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
