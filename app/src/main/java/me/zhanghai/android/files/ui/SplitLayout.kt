/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.View.MeasureSpec.EXACTLY
import android.view.ViewGroup
import android.view.WindowInsets

/**
 * Holds three children: the first pane, a divider and the second pane. Without the second pane the
 * first one fills the layout. The divider can be dragged to resize the panes.
 *
 * The panes have to be measured exactly, which is why this does not use a weighted LinearLayout.
 */
class SplitLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewGroup(context, attrs) {
    private var firstShare = 0.5f

    private var isSideBySide = true

    /** Called when the divider is pressed and held, with the divider as the anchor for a menu. */
    var onDividerLongPress: ((View) -> Unit)? = null

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onLongPress(event: MotionEvent) {
                divider.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onDividerLongPress?.invoke(divider)
            }
        }
    )

    private val first: View
        get() = getChildAt(0)
    private val divider: View
        get() = getChildAt(1)
    private val second: View
        get() = getChildAt(2)

    private val isSplit: Boolean
        get() = second.visibility != GONE

    private val dividerThickness: Int
        get() = (DIVIDER_DP * resources.displayMetrics.density).toInt()

    @SuppressLint("ClickableViewAccessibility")
    override fun onFinishInflate() {
        super.onFinishInflate()

        divider.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> parent.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_MOVE -> dragDividerTo(event)
            }
            true
        }
    }

    private fun dragDividerTo(event: MotionEvent) {
        val location = IntArray(2)
        getLocationOnScreen(location)
        val size = (if (isSideBySide) width else height) - dividerThickness
        if (size <= 0) {
            return
        }
        val position = if (isSideBySide) event.rawX - location[0] else event.rawY - location[1]
        firstShare = ((position - dividerThickness / 2f) / size).coerceIn(MIN_SHARE, 1f - MIN_SHARE)
        requestLayout()
    }

    /** Shows or hides the second pane, and lays the panes out side by side or one above the other. */
    fun update(isSplit: Boolean, sideBySide: Boolean) {
        isSideBySide = sideBySide
        // The handle is a short bar along the divider.
        (divider as ViewGroup).getChildAt(0).layoutParams.apply {
            val length = (HANDLE_LENGTH_DP * resources.displayMetrics.density).toInt()
            val thickness = (HANDLE_THICKNESS_DP * resources.displayMetrics.density).toInt()
            width = if (sideBySide) thickness else length
            height = if (sideBySide) length else thickness
        }
        divider.visibility = if (isSplit) VISIBLE else GONE
        second.visibility = if (isSplit) VISIBLE else GONE
        requestLayout()
    }

    /** Gives both panes the same size. */
    fun resetShare() {
        firstShare = 0.5f
        requestLayout()
    }

    private fun firstSize(total: Int): Int = ((total - dividerThickness) * firstShare).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)
        if (!isSplit) {
            first.measure(MeasureSpec.makeMeasureSpec(width, EXACTLY), exact(height))
            return
        }
        val thickness = dividerThickness
        if (isSideBySide) {
            val firstWidth = firstSize(width)
            first.measure(exact(firstWidth), exact(height))
            divider.measure(exact(thickness), exact(height))
            second.measure(exact(width - thickness - firstWidth), exact(height))
        } else {
            val firstHeight = firstSize(height)
            first.measure(exact(width), exact(firstHeight))
            divider.measure(exact(width), exact(thickness))
            second.measure(exact(width), exact(height - thickness - firstHeight))
        }
    }

    private fun exact(size: Int): Int = MeasureSpec.makeMeasureSpec(size, EXACTLY)

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val width = right - left
        val height = bottom - top
        if (!isSplit) {
            first.layout(0, 0, width, height)
            return
        }
        val thickness = dividerThickness
        if (isSideBySide) {
            val firstWidth = firstSize(width)
            first.layout(0, 0, firstWidth, height)
            divider.layout(firstWidth, 0, firstWidth + thickness, height)
            second.layout(firstWidth + thickness, 0, width, height)
        } else {
            val firstHeight = firstSize(height)
            first.layout(0, 0, width, firstHeight)
            divider.layout(0, firstHeight, width, firstHeight + thickness)
            second.layout(0, firstHeight + thickness, width, height)
        }
    }

    // Each pane takes its share of the system bar insets: the first one the top or left edge, the
    // second one the bottom or right edge.
    override fun dispatchApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (!isSplit) {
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
        private const val DIVIDER_DP = 16
        private const val HANDLE_LENGTH_DP = 48
        private const val HANDLE_THICKNESS_DP = 4
    }
}
