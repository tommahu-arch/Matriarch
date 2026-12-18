/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import java8.nio.file.Paths
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.removeFirst
import me.zhanghai.android.files.util.valueCompat

object BookmarkDirectories {
    fun add(bookmarkDirectory: BookmarkDirectory, icon: String? = null) {
        if (icon != null) {
            // Before the list changes, so that the drawer sees the icon with the new bookmark.
            setIcon(bookmarkDirectory.id, icon)
        }
        val bookmarkDirectories = Settings.BOOKMARK_DIRECTORIES.valueCompat.toMutableList()
            .apply { add(bookmarkDirectory) }
        Settings.BOOKMARK_DIRECTORIES.putValue(bookmarkDirectories)
    }

    fun addSeparator() {
        add(BookmarkDirectory(null, Paths.get("/")), BookmarkIcons.SEPARATOR)
    }

    fun setIcon(id: Long, icon: String?) {
        val old = Settings.BOOKMARK_ICONS.valueCompat[id]
        val icons = Settings.BOOKMARK_ICONS.valueCompat.toMutableMap()
        if (icon != null) icons[id] = icon else icons.remove(id)
        Settings.BOOKMARK_ICONS.putValue(icons)
        if (old != icon) {
            BookmarkIcons.release(application, old, id)
        }
    }

    fun move(fromPosition: Int, toPosition: Int) {
        val bookmarkDirectories = Settings.BOOKMARK_DIRECTORIES.valueCompat.toMutableList()
            .apply { add(toPosition, removeAt(fromPosition)) }
        Settings.BOOKMARK_DIRECTORIES.putValue(bookmarkDirectories)
    }

    fun replace(bookmarkDirectory: BookmarkDirectory) {
        val bookmarkDirectories = Settings.BOOKMARK_DIRECTORIES.valueCompat.toMutableList()
            .apply { this[indexOfFirst { it.id == bookmarkDirectory.id }] = bookmarkDirectory }
        Settings.BOOKMARK_DIRECTORIES.putValue(bookmarkDirectories)
    }

    fun remove(bookmarkDirectory: BookmarkDirectory) {
        val bookmarkDirectories = Settings.BOOKMARK_DIRECTORIES.valueCompat.toMutableList()
            .apply { removeFirst { it.id == bookmarkDirectory.id } }
        Settings.BOOKMARK_DIRECTORIES.putValue(bookmarkDirectories)
        setIcon(bookmarkDirectory.id, null)
    }
}
