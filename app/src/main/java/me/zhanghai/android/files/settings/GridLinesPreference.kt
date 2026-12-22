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
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.valueCompat

/** A row with a switch for the grid lines; tapping the title opens the screen where they are set. */
class GridLinesPreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {
    init {
        isPersistent = false
        widgetLayoutResource = R.layout.grid_lines_preference_widget
    }

    /** Redraws the row, after the grid lines were changed on their own screen. */
    fun refresh() = notifyChanged()

    override fun getSummary(): CharSequence {
        if (!Settings.GRID_ENABLED.valueCompat) {
            return context.getString(R.string.settings_grid_off)
        }
        val width = Settings.GRID_WIDTH.valueCompat.toIntOrNull() ?: 1
        val style = context.getString(
            when (Settings.GRID_STYLE.valueCompat) {
                "solid" -> R.string.settings_grid_style_solid
                "dotted" -> R.string.settings_grid_style_dotted
                else -> R.string.settings_grid_style_dashed
            }
        )
        val color = if (Settings.GRID_COLOR_MODE.valueCompat == "custom") {
            Settings.GRID_COLOR.valueCompat
        } else {
            context.getString(R.string.settings_grid_color_auto)
        }
        return context.getString(R.string.settings_grid_summary_format, style, width, color)
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        val switch = holder.findViewById(R.id.gridSwitch) as MaterialSwitch
        switch.setOnCheckedChangeListener(null)
        switch.isChecked = Settings.GRID_ENABLED.valueCompat
        switch.setOnCheckedChangeListener { _, checked ->
            Settings.GRID_ENABLED.putValue(checked)
            notifyChanged()
        }
    }

    override fun onClick() {
        context.startActivity(GridLinesActivity::class.createIntent())
    }
}
