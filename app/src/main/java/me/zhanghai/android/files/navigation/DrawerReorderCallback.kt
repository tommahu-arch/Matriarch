/*
 * Copyright (c) 2026 tommahu and Claude
 *
 * This file is part of Matriarch and is licensed under the GPL-3.0.
 */

package me.zhanghai.android.files.navigation

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.getColorByAttr

/**
 * A long press on a storage, SD card or bookmark lifts the row; it can be dragged within its own
 * group (storages and cards, or bookmarks). What was done is saved once, when it is dropped.
 */
class DrawerReorderCallback(
    private val adapter: NavigationListAdapter,
    private val swipeHelper: DrawerSwipeHelper,
    private val onDropped: (List<NavigationItem?>) -> Unit
) : ItemTouchHelper.Callback() {
    private var moved = false

    private fun groupOf(holder: RecyclerView.ViewHolder): Int {
        val position = holder.bindingAdapterPosition
        if (position == RecyclerView.NO_POSITION) return NavigationItem.DRAG_NONE
        return adapter.list.getOrNull(position)?.dragGroup ?: NavigationItem.DRAG_NONE
    }

    override fun isLongPressDragEnabled(): Boolean = true

    override fun isItemViewSwipeEnabled(): Boolean = false

    override fun getMovementFlags(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder
    ): Int =
        if (groupOf(viewHolder) != NavigationItem.DRAG_NONE) {
            makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
        } else {
            0
        }

    override fun canDropOver(
        recyclerView: RecyclerView,
        current: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean = groupOf(current) == groupOf(target)

    override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        val from = viewHolder.bindingAdapterPosition
        val to = target.bindingAdapterPosition
        if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION ||
            groupOf(viewHolder) != groupOf(target)) {
            return false
        }
        adapter.move(from, to)
        moved = true
        return true
    }

    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

    override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
        super.onSelectedChanged(viewHolder, actionState)

        if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
            swipeHelper.close(false)
            moved = false
            val itemView = viewHolder.itemView
            // The lifted row needs a background of its own to cast a shadow on the others.
            itemView.setTag(R.id.reorder_background_tag, itemView.background ?: NO_BACKGROUND)
            itemView.background = ColorDrawable(
                itemView.context.getColorByAttr(
                    com.google.android.material.R.attr.colorSurfaceContainerHigh
                )
            )
            itemView.elevation = 8f * itemView.resources.displayMetrics.density
        }
    }

    override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
        super.clearView(recyclerView, viewHolder)

        val itemView = viewHolder.itemView
        (itemView.getTag(R.id.reorder_background_tag) as? Drawable)?.let {
            itemView.background = if (it === NO_BACKGROUND) null else it
            itemView.setTag(R.id.reorder_background_tag, null)
            itemView.elevation = 0f
        }
        if (moved) {
            moved = false
            onDropped(adapter.list)
        }
    }

    companion object {
        private val NO_BACKGROUND = ColorDrawable(0)
    }
}
