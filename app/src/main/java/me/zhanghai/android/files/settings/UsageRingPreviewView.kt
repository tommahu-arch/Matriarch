/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import me.zhanghai.android.files.R
import me.zhanghai.android.files.ui.UsageRingView
import me.zhanghai.android.files.util.valueCompat
import kotlin.math.roundToInt

/**
 * Three sample drawer rows for the usage ring screen: one below the warning level, one at it and one
 * at the critical level, drawn the way the drawer draws them.
 */
class UsageRingPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {
    private class Row(val title: TextView, val subtitle: TextView, val ring: UsageRingView)

    private val rows: List<Row>

    init {
        orientation = VERTICAL
        val density = resources.displayMetrics.density
        rows = listOf(R.string.settings_usage_preview_ok, R.string.settings_usage_preview_warning,
            R.string.settings_usage_preview_critical).map { nameRes ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = (56 * density).toInt()
                setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
            }
            val icon = ImageView(context).apply {
                setImageResource(R.drawable.phone_icon_white_24dp)
                imageTintList = android.content.res.ColorStateList.valueOf(
                    MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
                )
            }
            row.addView(icon, LayoutParams((24 * density).toInt(), (24 * density).toInt()))
            val texts = LinearLayout(context).apply { orientation = VERTICAL }
            val title = TextView(context).apply {
                setText(nameRes)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
            }
            val subtitle = TextView(context).apply {
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                alpha = 0.7f
            }
            texts.addView(title)
            texts.addView(subtitle)
            row.addView(
                texts,
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (32 * density).toInt()
                }
            )
            val ring = UsageRingView(context)
            row.addView(ring, LayoutParams((32 * density).toInt(), (32 * density).toInt()))
            addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            Row(title, subtitle, ring)
        }
        update()
    }

    /** Draws the rows again from the current settings. */
    fun update() {
        val on = Settings.DRAWER_USAGE_RING.valueCompat
        val warning = Settings.DRAWER_USAGE_WARNING_PERCENT.valueCompat.toIntOrNull() ?: 75
        val critical = Settings.DRAWER_USAGE_CRITICAL_PERCENT.valueCompat.toIntOrNull() ?: 85
        val levels = listOf((warning / 2).coerceAtLeast(1), warning, maxOf(critical, warning))
        val textColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
        val warningColor = parse(Settings.DRAWER_USAGE_WARNING_COLOR.valueCompat)
        val criticalColor = parse(Settings.DRAWER_USAGE_CRITICAL_COLOR.valueCompat)
        for ((index, row) in rows.withIndex()) {
            val percent = levels[index].coerceIn(0, 100)
            row.subtitle.text = context.getString(R.string.settings_usage_preview_percent, percent)
            row.title.setTextColor(textColor)
            row.subtitle.setTextColor(textColor)
            row.ring.visibility = if (on) View.VISIBLE else View.INVISIBLE
            // The same rule as the drawer: the highest level reached decides the color.
            val color = when {
                percent >= critical -> criticalColor
                percent >= warning -> warningColor
                else -> null
            } ?: textColor
            row.ring.setUsage(percent / 100f, color)
        }
    }

    private fun parse(hex: String): Int? =
        try {
            Color.parseColor(hex)
        } catch (e: IllegalArgumentException) {
            null
        }
}
