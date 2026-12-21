/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import java8.nio.file.Path
import me.zhanghai.android.files.compat.getDrawableCompat

abstract class NavigationItem {
    abstract val id: Long

    open fun getIcon(context: Context): Drawable = context.getDrawableCompat(iconRes!!)

    /** Whether the icon takes the colour of the drawer's icons. */
    open val isIconTinted: Boolean
        get() = true

    @get:DrawableRes
    protected abstract val iconRes: Int?

    abstract fun getTitle(context: Context): String

    open fun getSubtitle(context: Context): String? = null

    /** Space used as a fraction from 0 to 1 for the drawer's usage ring, null when unknown. */
    open fun getUsageFraction(): Float? = null

    open fun isChecked(listener: Listener): Boolean = false

    abstract fun onClick(listener: Listener)

    open fun onLongClick(listener: Listener): Boolean = false

    /** A bookmark separator: drawn as a divider but still a row that can be moved. */
    open val isSeparator: Boolean
        get() = false

    /** Whether swiping the row right shows the remove, amend and setup actions. */
    open val isSwipeable: Boolean
        get() = false

    open val canRemove: Boolean
        get() = false

    open val hasSetup: Boolean
        get() = false

    /** Rows of the same group can be reordered among themselves by a long press and drag. */
    open val dragGroup: Int
        get() = DRAG_NONE

    open fun onRemove(listener: Listener) {}

    /** Change the name and icon. */
    open fun onAmend(listener: Listener) {}

    /** Configure the storage or the bookmark's path. */
    open fun onSetup(listener: Listener) {}

    interface Listener {
        val currentPath: Path
        fun navigateTo(path: Path)
        fun navigateToRoot(path: Path)
        fun launchIntent(intent: Intent)
        fun closeNavigationDrawer()
        val isSplitView: Boolean
        fun toggleSplitView()
        fun requestExit()
        fun confirmRemove(title: String, message: String, onConfirm: () -> Unit)
    }

    companion object {
        const val DRAG_NONE = 0
        const val DRAG_STORAGES = 1
        const val DRAG_BOOKMARKS = 2
    }
}
