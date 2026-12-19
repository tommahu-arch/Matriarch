/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.res.ColorStateList
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.ui.ReorderTouchCallback
import me.zhanghai.android.files.R
import me.zhanghai.android.files.compat.getDrawableCompat
import me.zhanghai.android.files.navigation.BookmarkIcons
import me.zhanghai.android.files.util.getColorByAttr
import me.zhanghai.android.files.databinding.BookmarkDirectoryItemBinding
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.navigation.BookmarkDirectory
import me.zhanghai.android.files.ui.SimpleAdapter
import me.zhanghai.android.files.util.layoutInflater

class BookmarkDirectoryListAdapter(
    private val listener: Listener
) : SimpleAdapter<BookmarkDirectory, BookmarkDirectoryListAdapter.ViewHolder>() {
    override val hasStableIds: Boolean
        get() = true

    override fun getItemId(position: Int): Long = getItem(position).id

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(
            BookmarkDirectoryItemBinding.inflate(parent.context.layoutInflater, parent, false)
        )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val bookmarkDirectory = getItem(position)
        val binding = holder.binding
        ReorderTouchCallback.startDragOnTouch(binding.dragHandleView, holder) { listener.touchHelper }
        binding.root.setOnClickListener { listener.editBookmarkDirectory(bookmarkDirectory) }
        val context = binding.root.context
        val icon = bookmarkDirectory.icon
        binding.iconImage.setImageDrawable(
            BookmarkIcons.load(context, icon) ?: context.getDrawableCompat(R.drawable.directory_icon_white_24dp)
        )
        binding.iconImage.imageTintList =
            if (BookmarkIcons.isTinted(icon)) ColorStateList.valueOf(context.getColorByAttr(androidx.appcompat.R.attr.colorControlNormal)) else null
        if (bookmarkDirectory.isSeparator) {
            binding.iconImage.setImageResource(R.drawable.drag_handle_icon_white_24dp)
            binding.iconImage.imageTintList = ColorStateList.valueOf(context.getColorByAttr(androidx.appcompat.R.attr.colorControlNormal))
            binding.nameText.setText(R.string.settings_bookmark_directory_separator)
            binding.pathText.setText(R.string.settings_bookmark_directory_separator_summary)
            return
        }
        binding.nameText.text = bookmarkDirectory.name
        binding.pathText.text = bookmarkDirectory.path.toUserFriendlyString()
    }

    class ViewHolder(val binding: BookmarkDirectoryItemBinding) : RecyclerView.ViewHolder(binding.root)

    interface Listener {
        /** The helper that drags the rows; it exists once the list is set up. */
        val touchHelper: androidx.recyclerview.widget.ItemTouchHelper

        fun editBookmarkDirectory(bookmarkDirectory: BookmarkDirectory)
        fun moveBookmarkDirectory(fromPosition: Int, toPosition: Int)
    }
}
