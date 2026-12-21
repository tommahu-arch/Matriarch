/*
 * Copyright (c) 2026 tommahu and Claude
 *
 * This file is part of Matriarch and is licensed under the GPL-3.0.
 */

package me.zhanghai.android.files.navigation

import android.animation.ValueAnimator
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Swipe a drawer row to the right to show its actions (remove, amend, settings), which sit just to
 * the left of the row. A swipe to the left is left to the drawer, which closes with it. At most
 * one row is open; touching another row, scrolling or opening an action closes it.
 */
class DrawerSwipeHelper(
    private val recyclerView: RecyclerView,
    /** Called once a row was opened by the user's own swipe. */
    private val onUserOpened: () -> Unit
) : RecyclerView.OnItemTouchListener {
    private val slop = ViewConfiguration.get(recyclerView.context).scaledTouchSlop

    var openHolder: NavigationListAdapter.ItemHolder? = null
        private set

    private var candidate: NavigationListAdapter.ItemHolder? = null
    private var dragging: NavigationListAdapter.ItemHolder? = null
    private var downX = 0f
    private var downY = 0f
    private var startOffset = 0f
    private var animator: ValueAnimator? = null

    init {
        recyclerView.addOnItemTouchListener(this)
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy != 0) {
                    close(false)
                }
            }
        })
    }

    override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                dragging = null
                val child = rv.findChildViewUnder(e.x, e.y)
                val holder = child?.let { rv.getChildViewHolder(it) } as? NavigationListAdapter.ItemHolder
                if (openHolder != null && holder !== openHolder) {
                    close(true)
                }
                candidate = holder?.takeIf { it.isSwipeable }
                startOffset = if (candidate != null && candidate === openHolder) {
                    candidate!!.revealWidth.toFloat()
                } else {
                    0f
                }
                // A touch on the open row's buttons belongs to the buttons.
                if (candidate != null && startOffset > 0 && child != null &&
                    e.x - child.left < startOffset) {
                    candidate = null
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val holder = candidate
                if (dragging == null && holder != null) {
                    val dx = e.x - downX
                    val dy = e.y - downY
                    if (abs(dx) > slop && abs(dx) > abs(dy) * 1.5f && (dx > 0 || startOffset > 0)) {
                        dragging = holder
                        animator?.cancel()
                        // Keep the drawer from taking the gesture over.
                        rv.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> candidate = null
        }
        return dragging != null
    }

    override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
        val holder = dragging ?: return
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE ->
                setOffset(holder, (startOffset + e.x - downX).coerceIn(0f, holder.revealWidth.toFloat()))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = null
                candidate = null
                val open = e.actionMasked == MotionEvent.ACTION_UP &&
                    holder.binding.itemLayout.translationX > holder.revealWidth / 2f
                if (open) {
                    openHolder?.takeIf { it !== holder }?.let { close(false) }
                    openHolder = holder
                    animateTo(holder, holder.revealWidth.toFloat())
                    onUserOpened()
                } else {
                    if (openHolder === holder) openHolder = null
                    animateTo(holder, 0f)
                }
            }
        }
    }

    override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}

    fun setOffset(holder: NavigationListAdapter.ItemHolder, offset: Float) {
        val binding = holder.binding
        binding.itemLayout.translationX = offset
        binding.actionsLayout.translationX = offset - holder.revealWidth
        binding.actionsLayout.visibility =
            if (offset > 0f) android.view.View.VISIBLE else android.view.View.GONE
    }

    private fun animateTo(
        holder: NavigationListAdapter.ItemHolder,
        target: Float,
        duration: Long = 160,
        onEnd: (() -> Unit)? = null
    ) {
        animator?.cancel()
        val from = holder.binding.itemLayout.translationX
        if (from == target) {
            onEnd?.invoke()
            return
        }
        animator = ValueAnimator.ofFloat(from, target).apply {
            this.duration = duration
            interpolator = DecelerateInterpolator()
            addUpdateListener { setOffset(holder, it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    onEnd?.invoke()
                }
            })
            start()
        }
    }

    fun close(animate: Boolean) {
        val holder = openHolder ?: return
        openHolder = null
        if (animate) {
            animateTo(holder, 0f)
        } else {
            animator?.cancel()
            setOffset(holder, 0f)
        }
    }

    /** Closes the open row; true when there was one (the touch that did it is then spent). */
    fun closeIfOpen(): Boolean {
        if (openHolder == null) {
            return false
        }
        close(true)
        return true
    }

    /** A new row was bound to [holder], which may have been open before. */
    fun reset(holder: NavigationListAdapter.ItemHolder) {
        if (openHolder === holder) openHolder = null
        setOffset(holder, 0f)
    }

    /** Slides the row open and shut again, so that the actions are seen to be there. */
    fun peek(holder: NavigationListAdapter.ItemHolder) {
        if (!holder.isSwipeable || openHolder != null || dragging != null) {
            return
        }
        animateTo(holder, holder.revealWidth.toFloat(), 380) {
            holder.itemView.postDelayed({
                if (openHolder == null && dragging == null) animateTo(holder, 0f, 320)
            }, 900)
        }
    }
}
