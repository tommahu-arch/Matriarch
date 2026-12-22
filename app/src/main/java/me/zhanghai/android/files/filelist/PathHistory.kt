/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import java8.nio.file.Path

/** The folders a tab has shown, for going back and forward (Alt+Left, Alt+Right). */
class PathHistory(first: Path) {
    private val paths = mutableListOf(first)
    private var index = 0

    /** True while going back or forward, so that the move itself is not recorded. */
    var replaying = false

    fun record(path: Path) {
        if (replaying || paths[index] == path) {
            return
        }
        while (paths.size > index + 1) {
            paths.removeAt(paths.lastIndex)
        }
        paths.add(path)
        index++
        if (paths.size > MAX_SIZE) {
            paths.removeAt(0)
            index--
        }
    }

    fun back(): Path? = if (index > 0) paths[--index] else null

    fun forward(): Path? = if (index < paths.lastIndex) paths[++index] else null

    private companion object {
        const val MAX_SIZE = 100
    }
}
