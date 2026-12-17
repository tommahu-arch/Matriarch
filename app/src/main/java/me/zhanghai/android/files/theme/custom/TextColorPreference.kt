/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.theme.custom

import android.content.Context
import android.util.AttributeSet
import com.takisoft.preferencex.PreferenceFragmentCompat

/**
 * The colour of the text, picked like the accent colour. "System colors" keeps the theme's own
 * text colour.
 */
class TextColorPreference(context: Context, attrs: AttributeSet?) :
    AccentColorPreference(context, attrs) {
    init {
        // Unlike the accent colour, this does not need dynamic colours.
        isVisible = true
    }

    companion object {
        init {
            PreferenceFragmentCompat.registerPreferenceFragment(
                TextColorPreference::class.java, AccentColorPreferenceDialogFragment::class.java
            )
        }
    }
}
