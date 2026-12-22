/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.trash

import java8.nio.file.Path
import java8.nio.file.Paths
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filejob.FileJob
import me.zhanghai.android.files.undo.UndoAction
import me.zhanghai.android.files.undo.UndoJournal
import me.zhanghai.android.files.util.showToast
import java.io.IOException
import java.io.InterruptedIOException

/** Takes the trash items with these ids back to where they were (for undoing a delete). */
class RestoreTrashJob(private val ids: List<String>) : FileJob() {
    @Throws(IOException::class)
    override fun run() {
        val entries = Trash.entries().filter { it.id in ids }
        val restored = mutableListOf<Path>()
        var failure: IOException? = null
        try {
            for (entry in entries) {
                try {
                    restored.add(Paths.get(Trash.restore(entry).path))
                } catch (e: InterruptedIOException) {
                    throw e
                } catch (e: IOException) {
                    e.printStackTrace()
                    if (failure == null) {
                        failure = e
                    }
                }
                if (Thread.currentThread().isInterrupted) {
                    throw InterruptedIOException()
                }
            }
        } finally {
            if (restored.isNotEmpty()) {
                UndoJournal.record(UndoAction.Restore(restored), undoMode)
            }
        }
        if (restored.isNotEmpty()) {
            service.showToast(
                service.resources.getQuantityString(
                    R.plurals.trash_restored_format, restored.size, restored.size
                )
            )
        }
        if (restored.size < ids.size && failure == null) {
            failure = IOException("Not in the trash any more")
        }
        failure?.let { throw it }
    }
}
