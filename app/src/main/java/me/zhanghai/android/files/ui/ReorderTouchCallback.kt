/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.graphics.drawable.ColorDrawable
import android.view.MotionEvent
import android.view.View
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.getColorByAttr

/**
 * Drag to reorder with [ItemTouchHelper], started by touching a handle view (see
 * [startDragOnTouch]). The adapter's list is rearranged while the item moves, and what was done is
 * reported once, when it is dropped. Replaces the AdvancedRecyclerView drag and drop manager.
 *
 * @param moveInAdapter rearranges the adapter's own list and notifies it (not the saved data)
 * @param onDropped called with the position the item was picked up from and dropped at
 */
class ReorderTouchCallback(
    private val moveInAdapter: (Int, Int) -> Unit,
    private val onDropped: (Int, Int) -> Unit
) : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
    private var dragFrom = RecyclerView.NO_POSITION

    override fun isLongPressDragEnabled(): Boolean = false

    override fun isItemViewSwipeEnabled(): Boolean = false

    override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        val from = viewHolder.bindingAdapterPosition
        val to = target.bindingAdapterPosition
        if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) {
            return false
        }
        moveInAdapter(from, to)
        return true
    }

    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

    override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
        super.onSelectedChanged(viewHolder, actionState)

        if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
            dragFrom = viewHolder.bindingAdapterPosition
            val itemView = viewHolder.itemView
            // The lifted row needs a background of its own to cast a shadow on the others.
            itemView.setTag(R.id.reorder_background_tag, itemView.background ?: NO_BACKGROUND)
            itemView.background = ColorDrawable(
                itemView.context.getColorByAttr(
                    com.google.android.material.R.attr.colorSurfaceContainerHigh
                )
            )
        }
    }

    override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
        super.clearView(recyclerView, viewHolder)

        val itemView = viewHolder.itemView
        (itemView.getTag(R.id.reorder_background_tag) as? android.graphics.drawable.Drawable)
            ?.let {
                itemView.background = if (it === NO_BACKGROUND) null else it
                itemView.setTag(R.id.reorder_background_tag, null)
            }
        val from = dragFrom
        dragFrom = RecyclerView.NO_POSITION
        val to = viewHolder.bindingAdapterPosition
        if (from != RecyclerView.NO_POSITION && to != RecyclerView.NO_POSITION && from != to) {
            onDropped(from, to)
        }
    }

    companion object {
        private val NO_BACKGROUND = ColorDrawable(0)

        /** Starts dragging the row of [holder] when [handle] is touched. */
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        fun startDragOnTouch(
            handle: View,
            holder: RecyclerView.ViewHolder,
            touchHelper: () -> ItemTouchHelper
        ) {
            handle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    touchHelper().startDrag(holder)
                }
                false
            }
        }
    }
}
