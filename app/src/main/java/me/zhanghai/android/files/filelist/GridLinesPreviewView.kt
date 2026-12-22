/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors
import me.zhanghai.android.files.R

/** A few sample rows with the grid lines as currently set. */
class GridLinesPreviewView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val painter = GridLines.Painter()
    private val density = resources.displayMetrics.density
    private val rowHeight = 56 * density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16 * density }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12 * density }

    init {
        painter.spec = GridLines.current()
    }

    fun update(spec: GridLines.Spec) {
        painter.spec = spec
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            (rowHeight * ROWS).toInt()
        )
    }

    override fun onDraw(canvas: Canvas) {
        val text = MaterialColors.getColor(
            this, com.google.android.material.R.attr.colorOnSurface, Color.GRAY
        )
        val subText = MaterialColors.getColor(
            this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY
        )
        textPaint.color = text
        subPaint.color = subText
        for (row in 0 until ROWS) {
            val top = row * rowHeight
            canvas.drawText(
                context.getString(R.string.settings_grid_preview_name_format, row + 1),
                16 * density, top + 24 * density, textPaint
            )
            canvas.drawText("21-Dec-26 22:47:36", 16 * density, top + 42 * density, subPaint)
            painter.draw(canvas, this, 0f, width.toFloat(), top + rowHeight)
        }
    }

    private companion object {
        const val ROWS = 4
    }
}
