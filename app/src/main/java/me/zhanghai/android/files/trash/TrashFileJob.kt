/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.trash

import me.zhanghai.android.files.R
import me.zhanghai.android.files.filejob.FileJob
import me.zhanghai.android.files.undo.UndoAction
import me.zhanghai.android.files.undo.UndoJournal
import me.zhanghai.android.files.util.showToast
import java.io.IOException
import java.io.InterruptedIOException
import java8.nio.file.Path

/** Moves files and folders to the trash; the rest of the paths are still tried if one fails. */
class TrashFileJob(private val paths: List<Path>) : FileJob() {
    @Throws(IOException::class)
    override fun run() {
        var moved = 0
        var failure: IOException? = null
        val ids = mutableListOf<String>()
        val originals = mutableListOf<Path>()
        try {
            trashAll(ids, originals)?.let { failure = it }
            moved = ids.size
        } finally {
            if (ids.isNotEmpty()) {
                UndoJournal.record(UndoAction.Trash(ids, originals), undoMode)
            }
        }
        if (moved > 0) {
            service.showToast(
                service.resources.getQuantityString(R.plurals.trash_moved_format, moved, moved)
            )
        }
        failure?.let { throw it }
    }

    /** Returns the first failure, if any; what was moved is added to the lists. */
    private fun trashAll(ids: MutableList<String>, originals: MutableList<Path>): IOException? {
        var failure: IOException? = null
        for (path in paths) {
            try {
                ids.add(Trash.moveToTrash(path))
                originals.add(path)
            } catch (e: InterruptedIOException) {
                throw e
            } catch (e: IOException) {
                e.printStackTrace()
                if (failure == null) {
                    failure = e
                }
            }
            throwIfInterrupted()
        }
        return failure
    }

    private fun throwIfInterrupted() {
        if (Thread.currentThread().isInterrupted) {
            throw InterruptedIOException()
        }
    }
}
