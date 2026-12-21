/*
 * Copyright (c) 2026 tommahu and Claude
 *
 * This file is part of Matriarch and is licensed under the GPL-3.0.
 */

package me.zhanghai.android.files.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import kotlin.math.roundToInt

/**
 * A ring that fills clockwise from the top as far as the space used, with the whole percentage in
 * the middle (no percent sign). Only the used part is drawn, there is no track.
 */
class UsageRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val density = resources.displayMetrics.density

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3f * density
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 9f, resources.displayMetrics
        )
    }

    private val bounds = RectF()

    private var fraction = 0f
    private var label = ""

    fun setUsage(fraction: Float, color: Int) {
        this.fraction = fraction.coerceIn(0f, 1f)
        label = (this.fraction * 100).roundToInt().toString()
        arcPaint.color = color
        textPaint.color = color
        contentDescription = "$label %"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val inset = arcPaint.strokeWidth / 2f
        bounds.set(inset, inset, width - inset, height - inset)
        if (fraction > 0f) {
            canvas.drawArc(bounds, -90f, 360f * fraction, false, arcPaint)
        }
        val y = height / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, width / 2f, y, textPaint)
    }
}
