/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.os.Bundle
import me.zhanghai.android.files.R
import me.zhanghai.android.files.theme.custom.CustomColors
import me.zhanghai.android.files.theme.custom.CustomThemeHelper
import me.zhanghai.android.files.ui.PreferenceFragmentCompat

class CustomColorsPreferenceFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.custom_colors)

        preferenceScreen.findPreference<androidx.preference.Preference>(
            getString(R.string.pref_key_custom_colors_reset)
        )!!.setOnPreferenceClickListener {
            CustomColors.reset()
            // Recreates the activities if a colour was set, which also redraws this screen.
            CustomThemeHelper.sync()
            true
        }
    }
}
