/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.util.AttributeSet
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.valueCompat

/** The grid lines row of the settings: a switch, and the screen with their options. */
class GridLinesPreference(context: Context, attrs: AttributeSet?) :
    SwitchScreenPreference(context, attrs) {
    override val enabledSetting: SettingLiveData<Boolean>
        get() = Settings.GRID_ENABLED

    override val screenActivity: Class<*>
        get() = GridLinesActivity::class.java

    override fun getSummary(): CharSequence {
        if (!Settings.GRID_ENABLED.valueCompat) {
            return context.getString(R.string.settings_grid_off)
        }
        val width = Settings.GRID_WIDTH.valueCompat.toIntOrNull() ?: 1
        val style = context.getString(
            when (Settings.GRID_STYLE.valueCompat) {
                "solid" -> R.string.settings_grid_style_solid
                "dashed" -> R.string.settings_grid_style_dashed
                else -> R.string.settings_grid_style_dotted
            }
        )
        val color = if (Settings.GRID_COLOR_MODE.valueCompat == "custom") {
            Settings.GRID_COLOR.valueCompat
        } else {
            context.getString(R.string.settings_grid_color_auto)
        }
        return context.getString(R.string.settings_grid_summary_format, style, width, color)
    }
}
