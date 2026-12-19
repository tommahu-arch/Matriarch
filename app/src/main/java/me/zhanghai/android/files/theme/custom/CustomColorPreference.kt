/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.theme.custom

import android.content.Context
import android.util.AttributeSet
import me.zhanghai.android.files.R
import me.zhanghai.android.files.ui.PreferenceFragmentCompat

/**
 * A colour that replaces a generated one; empty for the generated colour. The default value in the
 * layout only seeds the colour dialog.
 */
class CustomColorPreference(context: Context, attrs: AttributeSet?) :
    AccentColorPreference(context, attrs) {
    override fun onSetInitialValue(defaultValue: Any?) {
        value = CustomColors.stringValue(key)
    }

    override fun getSummary(): CharSequence =
        AccentColor.parse(value)?.let { AccentColor.format(it) }
            ?: context.getString(R.string.settings_custom_color_auto)

    companion object {
        init {
            PreferenceFragmentCompat.registerDialog(CustomColorPreference::class.java) {
                CustomColorPreferenceDialogFragment()
            }
        }
    }
}
