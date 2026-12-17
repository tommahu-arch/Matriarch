/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.theme.custom

import me.zhanghai.android.files.R

class CustomColorPreferenceDialogFragment : AccentColorPreferenceDialogFragment() {
    override val neutralButtonTextRes: Int
        get() = R.string.settings_custom_color_auto

    override val neutralValue: String
        get() = ""

    override fun onValueSet() {
        CustomThemeHelper.sync()
    }
}
