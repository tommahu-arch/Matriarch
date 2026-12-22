/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.theme.custom.AccentColor
import me.zhanghai.android.files.util.valueCompat

/** The lines under the rows of the file list (Settings > Grid lines), shared by the list and the preview. */
object GridLines {
    enum class Style { SOLID, DASHED, DOTTED }

    /** The thickness can be typed up to this many pixels. */
    const val MAX_WIDTH = 20

    /** [customColor] is null for the automatic colour. */
    data class Spec(
        val enabled: Boolean,
        val widthPx: Int,
        val style: Style,
        val customColor: Int?
    )

    fun current(): Spec =
        Spec(
            Settings.GRID_ENABLED.valueCompat,
            (Settings.GRID_WIDTH.valueCompat.toIntOrNull() ?: 1).coerceIn(1, MAX_WIDTH),
            when (Settings.GRID_STYLE.valueCompat) {
                "solid" -> Style.SOLID
                "dashed" -> Style.DASHED
                else -> Style.DOTTED
            },
            if (Settings.GRID_COLOR_MODE.valueCompat == "custom") {
                AccentColor.parse(Settings.GRID_COLOR.valueCompat)
            } else {
                null
            }
        )

    /** Draws one line; set [spec] first. */
    class Painter {
        private val paint = Paint().apply {
            style = Paint.Style.STROKE
            isAntiAlias = false
        }

        var spec = Spec(false, 1, Style.DASHED, null)
            set(value) {
                field = value
                paint.strokeWidth = value.widthPx.toFloat()
                val width = value.widthPx.toFloat()
                // A 1 px round dot without smoothing loses pixels where it falls between two, so
                // at that thickness the dots are 1 px squares on whole pixels; thicker ones are round.
                val roundDots = value.style == Style.DOTTED && value.widthPx > 1
                paint.strokeCap = if (roundDots) Paint.Cap.ROUND else Paint.Cap.BUTT
                paint.isAntiAlias = roundDots
                paint.pathEffect = when (value.style) {
                    Style.SOLID -> null
                    Style.DASHED -> DashPathEffect(floatArrayOf(6f * width, 4f * width), 0f)
                    // Zero-length dashes with round caps are dots as wide as the line.
                    Style.DOTTED -> if (roundDots) {
                        DashPathEffect(floatArrayOf(0.01f, 3f * width), 0f)
                    } else {
                        DashPathEffect(floatArrayOf(width, 3f * width), 0f)
                    }
                }
            }

        /** The line sits on the last [Spec.widthPx] pixel rows above [bottom]. */
        fun draw(canvas: Canvas, view: View, left: Float, right: Float, bottom: Float) {
            if (!spec.enabled) {
                return
            }
            paint.color = spec.customColor ?: automaticColor(view)
            val y = bottom - spec.widthPx / 2f
            canvas.drawLine(left, y, right, y, paint)
        }

        private fun automaticColor(view: View): Int {
            val text = MaterialColors.getColor(
                view, com.google.android.material.R.attr.colorOnSurface, Color.GRAY
            )
            return ColorUtils.setAlphaComponent(text, FAINT_ALPHA)
        }
    }

    const val FAINT_ALPHA = 0x30
}
