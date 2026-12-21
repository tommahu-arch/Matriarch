/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.View.MeasureSpec.EXACTLY
import android.view.ViewConfiguration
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

    /** A 1 px view put under the finger, so that the menu opens where the divider was pressed. */
    private val menuAnchor = View(context)
    private var anchorX = 0
    private var anchorY = 0

    private var downX = 0f
    private var downY = 0f
    private var isDragging = false

    // Moving further than this starts a drag; a press that stays within it can become a long
    // press. The system's touch slop is too small for a thick finger on a divider.
    private val dragSlop = (DRAG_SLOP_DP * resources.displayMetrics.density).toInt()

    private val longPressRunnable = Runnable {
        if (!isDragging) {
            divider.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            anchorX = downX.toInt().coerceIn(0, (width - 1).coerceAtLeast(0))
            anchorY = downY.toInt().coerceIn(0, (height - 1).coerceAtLeast(0))
            menuAnchor.layout(anchorX, anchorY, anchorX + 1, anchorY + 1)
            onDividerLongPress?.invoke(menuAnchor)
        }
    }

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

        addView(menuAnchor, LayoutParams(1, 1))

        divider.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    val location = IntArray(2)
                    getLocationOnScreen(location)
                    downX = event.rawX - location[0]
                    downY = event.rawY - location[1]
                    isDragging = false
                    postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!isDragging) {
                        val location = IntArray(2)
                        getLocationOnScreen(location)
                        val dx = event.rawX - location[0] - downX
                        val dy = event.rawY - location[1] - downY
                        if (dx * dx + dy * dy > dragSlop * dragSlop) {
                            isDragging = true
                            removeCallbacks(longPressRunnable)
                        }
                    }
                    if (isDragging) {
                        dragDividerTo(event)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    removeCallbacks(longPressRunnable)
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
        menuAnchor.measure(exact(1), exact(1))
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
        menuAnchor.layout(anchorX, anchorY, anchorX + 1, anchorY + 1)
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
        if (statusBarInset != top) {
            statusBarInset = top
            invalidate()
        }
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

    private var statusBarInset = 0
    private val backgroundPaint = Paint()

    // The second pane's bar is painted under the status bar; the first pane leaves that strip in
    // the window background, so the second one is covered the same way.
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (isSplit && isSideBySide && statusBarInset > 0) {
            val attrs = context.obtainStyledAttributes(intArrayOf(android.R.attr.colorBackground))
            backgroundPaint.color = attrs.getColor(0, 0)
            attrs.recycle()
            val start = first.right.toFloat()
            canvas.drawRect(start, 0f, width.toFloat(), statusBarInset.toFloat(), backgroundPaint)
        }
    }

    companion object {
        private const val DRAG_SLOP_DP = 20
        private const val MIN_SHARE = 0.2f
        private const val DIVIDER_DP = 16
        private const val HANDLE_LENGTH_DP = 48
        private const val HANDLE_THICKNESS_DP = 4
    }
}
