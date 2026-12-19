/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.os.Bundle
import me.zhanghai.android.files.R
import me.zhanghai.android.files.ui.PreferenceFragmentCompat

class AddButtonPreferenceFragment : PreferenceFragmentCompat() {
    override fun onResume() {
        super.onResume()

        // The position is changed on its own screen.
        val position = me.zhanghai.android.files.ui.AddButtonStyle.position()
        findPreference<androidx.preference.Preference>(getString(R.string.pref_key_add_button_position))
            ?.summary = if (position == me.zhanghai.android.files.ui.AddButtonStyle.Position.DEFAULT) {
                getString(R.string.settings_add_button_position_summary_default)
            } else {
                getString(
                    R.string.settings_add_button_position_summary_custom_format,
                    getString(
                        when (position.corner) {
                            me.zhanghai.android.files.ui.AddButtonStyle.Corner.TOP_LEFT ->
                                R.string.settings_add_button_anchor_top_left
                            me.zhanghai.android.files.ui.AddButtonStyle.Corner.TOP_RIGHT ->
                                R.string.settings_add_button_anchor_top_right
                            me.zhanghai.android.files.ui.AddButtonStyle.Corner.BOTTOM_LEFT ->
                                R.string.settings_add_button_anchor_bottom_left
                            me.zhanghai.android.files.ui.AddButtonStyle.Corner.BOTTOM_RIGHT ->
                                R.string.settings_add_button_anchor_bottom_right
                        }
                    ),
                    position.dx, position.dy
                )
            }
    }

    override fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.add_button)
    }
}
