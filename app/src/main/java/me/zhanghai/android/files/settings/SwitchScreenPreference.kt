/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.util.AttributeSet
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.materialswitch.MaterialSwitch
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.valueCompat

/**
 * A row with a switch; tapping its title opens a screen with the feature's options. The summary is
 * worked out when the row is drawn, and [refresh] draws it again after the options changed.
 */
abstract class SwitchScreenPreference(context: Context, attrs: AttributeSet?) :
    Preference(context, attrs) {
    init {
        isPersistent = false
        widgetLayoutResource = R.layout.grid_lines_preference_widget
    }

    protected abstract val enabledSetting: SettingLiveData<Boolean>

    protected abstract val screenActivity: Class<*>

    /** Redraws the row, after the options were changed on their own screen. */
    fun refresh() = notifyChanged()

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        val switch = holder.findViewById(R.id.gridSwitch) as MaterialSwitch
        switch.setOnCheckedChangeListener(null)
        switch.isChecked = enabledSetting.valueCompat
        switch.setOnCheckedChangeListener { _, checked ->
            enabledSetting.putValue(checked)
            notifyChanged()
        }
    }

    override fun onClick() {
        context.startActivity(android.content.Intent(context, screenActivity))
    }
}
