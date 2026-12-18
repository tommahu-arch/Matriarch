/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout

/**
 * Holds three children: the first pane, a divider and the second pane. Without the second pane the
 * first one fills the layout. The divider can be dragged to resize the panes.
 */
class SplitLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {
    private var firstShare = 0.5f

    private val first: View
        get() = getChildAt(0)
    private val divider: View
        get() = getChildAt(1)
    private val second: View
        get() = getChildAt(2)

    /** Whether the panes sit side by side, so that the divider is a vertical bar. */
    private val isSideBySide: Boolean
        get() = orientation == HORIZONTAL

    @SuppressLint("ClickableViewAccessibility")
    override fun onFinishInflate() {
        super.onFinishInflate()

        divider.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    dragDividerTo(event)
                    true
                }
                else -> true
            }
        }
    }

    private fun dragDividerTo(event: MotionEvent) {
        val location = IntArray(2)
        getLocationOnScreen(location)
        val size = (if (isSideBySide) width else height) - dividerSize()
        if (size <= 0) {
            return
        }
        val position = if (isSideBySide) event.rawX - location[0] else event.rawY - location[1]
        firstShare = ((position - dividerSize() / 2f) / size).coerceIn(MIN_SHARE, 1f - MIN_SHARE)
        applyWeights()
    }

    private fun dividerSize(): Int = if (isSideBySide) divider.width else divider.height

    /** Shows or hides the second pane, and lays the panes out side by side or one above the other. */
    fun update(isSplit: Boolean, sideBySide: Boolean) {
        orientation = if (sideBySide) HORIZONTAL else VERTICAL
        divider.visibility = if (isSplit) VISIBLE else GONE
        second.visibility = if (isSplit) VISIBLE else GONE
        applyWeights()
    }

    private fun applyWeights() {
        val isSplit = second.visibility != GONE
        val side = isSideBySide
        fun LayoutParams.setSize(main: Int, weight: Float) {
            width = if (side) main else LayoutParams.MATCH_PARENT
            height = if (side) LayoutParams.MATCH_PARENT else main
            this.weight = weight
        }
        (first.layoutParams as LayoutParams).apply {
            if (isSplit) setSize(0, firstShare) else setSize(LayoutParams.MATCH_PARENT, 0f)
        }
        (divider.layoutParams as LayoutParams).apply {
            val thickness = (DIVIDER_DP * resources.displayMetrics.density).toInt()
            setSize(thickness, 0f)
        }
        (second.layoutParams as LayoutParams).apply {
            if (isSplit) setSize(0, 1f - firstShare) else setSize(LayoutParams.MATCH_PARENT, 0f)
        }
        requestLayout()
    }

    // Each pane takes its share of the system bar insets: the first one the top or left edge, the
    // second one the bottom or right edge.
    override fun dispatchApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (second.visibility == GONE) {
            return first.dispatchApplyWindowInsets(insets)
        }
        val left = insets.systemWindowInsetLeft
        val top = insets.systemWindowInsetTop
        val right = insets.systemWindowInsetRight
        val bottom = insets.systemWindowInsetBottom
        if (isSideBySide) {
            first.dispatchApplyWindowInsets(insets.replaceSystemWindowInsets(left, top, 0, bottom))
            second.dispatchApplyWindowInsets(insets.replaceSystemWindowInsets(0, top, right, bottom))
        } else {
            first.dispatchApplyWindowInsets(insets.replaceSystemWindowInsets(left, top, right, 0))
            second.dispatchApplyWindowInsets(
                insets.replaceSystemWindowInsets(left, 0, right, bottom)
            )
        }
        return insets.consumeSystemWindowInsets()
    }

    companion object {
        private const val MIN_SHARE = 0.2f
        private const val DIVIDER_DP = 8
    }
}
