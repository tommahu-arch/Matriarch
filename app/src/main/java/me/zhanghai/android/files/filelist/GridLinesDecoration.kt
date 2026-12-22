/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.graphics.Canvas
import androidx.recyclerview.widget.RecyclerView

/** Thin lines under the rows of the file list, as set in Settings > Grid lines. */
class GridLinesDecoration : RecyclerView.ItemDecoration() {
    private val painter = GridLines.Painter()

    /** Returns whether anything changed, so that the list needs drawing again. */
    fun update(spec: GridLines.Spec): Boolean {
        if (spec == painter.spec) {
            return false
        }
        painter.spec = spec
        return true
    }

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        if (!painter.spec.enabled) {
            return
        }
        val left = parent.paddingLeft.toFloat()
        val right = (parent.width - parent.paddingRight).toFloat()
        for (index in 0 until parent.childCount) {
            val child = parent.getChildAt(index)
            // Moves with the item while it animates.
            painter.draw(canvas, parent, left, right, child.bottom + child.translationY)
        }
    }
}
