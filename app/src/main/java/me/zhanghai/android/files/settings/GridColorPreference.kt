/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.util.AttributeSet
import me.zhanghai.android.files.R
import me.zhanghai.android.files.theme.custom.AccentColor
import me.zhanghai.android.files.theme.custom.AccentColorPreference
import me.zhanghai.android.files.theme.custom.AccentColorPreferenceDialogFragment
import me.zhanghai.android.files.ui.PreferenceFragmentCompat

/** The colour of the grid lines in custom mode: the colour swatch and picker of the Colors screen. */
class GridColorPreference(context: Context, attrs: AttributeSet?) :
    AccentColorPreference(context, attrs) {
    init {
        // The base class hides itself without dynamic colours; this one does not need them.
        isVisible = true
    }

    override fun getSummary(): CharSequence = value

    companion object {
        init {
            PreferenceFragmentCompat.registerDialog(GridColorPreference::class.java) {
                ResettableColorPreferenceDialogFragment()
            }
        }
    }
}

/** A colour setting that is changed by tapping its swatch, with a button that goes back to the default. */
class UsageColorPreference(context: Context, attrs: AttributeSet?) :
    AccentColorPreference(context, attrs) {
    init {
        isVisible = true
    }

    override fun getSummary(): CharSequence = value

    companion object {
        init {
            PreferenceFragmentCompat.registerDialog(UsageColorPreference::class.java) {
                ResettableColorPreferenceDialogFragment()
            }
        }
    }
}

/** The colour picker of the Colors screen (hex field and palette) with a Reset button. */
class ResettableColorPreferenceDialogFragment : AccentColorPreferenceDialogFragment() {
    override val neutralButtonTextRes: Int
        get() = R.string.settings_color_reset

    override val neutralValue: String
        get() = AccentColor.format(preference.defaultColor)
}
