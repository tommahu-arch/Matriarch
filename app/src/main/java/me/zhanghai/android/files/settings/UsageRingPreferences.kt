/*
 * Copyright (c) 2026 tommahu and Claude
 *
 * This file is part of Matriarch and is licensed under the GPL-3.0.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.text.InputType
import android.util.AttributeSet
import android.widget.Toast
import androidx.preference.EditTextPreference
import me.zhanghai.android.files.R

/** A whole percentage from 1 to 100 (the thresholds of the drawer's usage ring). */
class UsagePercentPreference(context: Context, attrs: AttributeSet?) :
    EditTextPreference(context, attrs) {
    init {
        setOnBindEditTextListener {
            it.inputType = InputType.TYPE_CLASS_NUMBER
            it.setSelection(it.text.length)
        }
    }

    override fun setText(text: String?) {
        val value = text?.trim()?.toIntOrNull()
        if (value == null || value !in 1..100) {
            Toast.makeText(context, R.string.settings_drawer_usage_percent_error, Toast.LENGTH_SHORT)
                .show()
            return
        }
        super.setText(value.toString())
    }
}

/** A colour as `#RRGGBB`, kept in upper case. */
class UsageColorPreference(context: Context, attrs: AttributeSet?) :
    EditTextPreference(context, attrs) {
    init {
        setOnBindEditTextListener { it.setSelection(it.text.length) }
    }

    override fun setText(text: String?) {
        val value = text?.trim()
        if (value == null || !HEX.matches(value)) {
            Toast.makeText(context, R.string.settings_drawer_usage_color_error, Toast.LENGTH_SHORT)
                .show()
            return
        }
        super.setText("#" + value.removePrefix("#").uppercase())
    }

    companion object {
        private val HEX = Regex("^#?[0-9A-Fa-f]{6}$")
    }
}
