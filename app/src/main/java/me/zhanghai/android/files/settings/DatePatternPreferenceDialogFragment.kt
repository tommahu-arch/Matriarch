/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import java.time.Instant
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.formatWithPattern
import me.zhanghai.android.files.ui.MaterialPreferenceDialogFragmentCompat
import me.zhanghai.android.files.util.valueCompat
import me.zhanghai.android.files.util.withTheme

/** Edit the date pattern with a preview of the current date and time that ticks every second. */
class DatePatternPreferenceDialogFragment : MaterialPreferenceDialogFragmentCompat() {
    override val preference: DatePatternPreference
        get() = super.preference as DatePatternPreference

    private var initialText: String? = null

    private lateinit var patternEdit: EditText

    private var initialUppercase: Boolean? = null

    private lateinit var uppercaseCheck: CheckBox

    private lateinit var previewText: TextView

    private val tick = object : Runnable {
        override fun run() {
            // A tick that was already queued when the dialog closed must not touch it.
            if (!isAdded || context == null) {
                return
            }
            updatePreview()
            previewText.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        initialText = savedInstanceState?.getString(STATE_TEXT)
        initialUppercase = savedInstanceState?.getBoolean(STATE_UPPERCASE)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putString(STATE_TEXT, patternEdit.text.toString())
        outState.putBoolean(STATE_UPPERCASE, uppercaseCheck.isChecked)
    }

    override fun onCreateDialogView(context: Context): View? =
        super.onCreateDialogView(context.withTheme(theme))

    override fun onBindDialogView(view: View) {
        super.onBindDialogView(view)

        ViewCompat.requireViewById<TextView>(view, R.id.message).text = preference.dialogMessage
        patternEdit = ViewCompat.requireViewById(view, R.id.pattern)
        uppercaseCheck = ViewCompat.requireViewById(view, R.id.uppercase)
        previewText = ViewCompat.requireViewById(view, R.id.preview)
        patternEdit.doAfterTextChanged {
            updatePreview()
            updatePositiveButton()
        }
        uppercaseCheck.isChecked = initialUppercase ?: Settings.DATE_UPPERCASE.valueCompat
        uppercaseCheck.setOnCheckedChangeListener { _, _ -> updatePreview() }
        patternEdit.setText(initialText ?: preference.value)
        patternEdit.setSelection(patternEdit.text.length)
    }

    override fun needInputMethod(): Boolean = true

    override fun onStart() {
        super.onStart()

        updatePositiveButton()
        previewText.removeCallbacks(tick)
        previewText.post(tick)
    }

    override fun onStop() {
        previewText.removeCallbacks(tick)

        super.onStop()
    }

    override fun onDestroyView() {
        if (this::previewText.isInitialized) {
            previewText.removeCallbacks(tick)
        }

        super.onDestroyView()
    }

    /** The formatted current time, an empty string for the system format, or null if invalid. */
    private fun format(pattern: String): String? =
        if (pattern.isEmpty()) {
            ""
        } else {
            Instant.now().formatWithPattern(pattern, uppercaseCheck.isChecked)
        }

    private fun updatePreview() {
        val example = format(patternEdit.text.toString().trim())
        previewText.text = when {
            example == null -> getString(R.string.settings_date_format_invalid)
            example.isEmpty() -> getString(R.string.settings_date_format_summary_system)
            else -> getString(R.string.settings_date_format_preview_format, example)
        }
    }

    private fun updatePositiveButton() {
        val button = (dialog as AlertDialog?)?.getButton(AlertDialog.BUTTON_POSITIVE) ?: return
        button.isEnabled = format(patternEdit.text.toString().trim()) != null
    }

    override fun onDialogClosed(positiveResult: Boolean) {
        if (!positiveResult) {
            return
        }
        // Save the checkbox first, so that the summary shows the example with it.
        Settings.DATE_UPPERCASE.putValue(uppercaseCheck.isChecked)
        preference.value = patternEdit.text.toString().trim()
    }

    companion object {
        private const val STATE_TEXT = "text"
        private const val STATE_UPPERCASE = "uppercase"
    }
}
