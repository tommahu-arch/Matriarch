/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.undo

import android.content.Context
import java8.nio.file.Path
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filejob.FileJob
import me.zhanghai.android.files.filejob.FileJobService
import me.zhanghai.android.files.filejob.RenameFileJob
import me.zhanghai.android.files.filejob.MoveFileJob
import me.zhanghai.android.files.trash.RestoreTrashJob
import me.zhanghai.android.files.trash.TrashFileJob
import me.zhanghai.android.files.util.showToast

/** Where a recorded action goes: a new action of the person, an undo, or a redo. */
enum class UndoMode { NEW, UNDONE, REDONE }

/**
 * What a finished job did, with the job that takes it back. Only reversible operations are kept: rename,
 * move and move to the trash. Copying and creating are not (undoing them would delete data).
 */
sealed class UndoAction {
    abstract fun reverseJobs(): List<FileJob>

    abstract fun describe(context: Context): String

    class Rename(val path: Path, val newPath: Path) : UndoAction() {
        override fun reverseJobs(): List<FileJob> =
            listOf(RenameFileJob(newPath, path.fileName.toString()))

        override fun describe(context: Context): String =
            context.getString(R.string.undo_rename_format, path.fileName.toString())
    }

    /** Files moved from one folder, [from] to [to] being the same index. */
    class Move(val from: List<Path>, val to: List<Path>) : UndoAction() {
        override fun reverseJobs(): List<FileJob> {
            val parent = from.first().parent ?: return emptyList()
            return listOf(MoveFileJob(to, parent))
        }

        override fun describe(context: Context): String =
            context.getString(R.string.undo_move_format, from.size)
    }

    /** Items put in the trash: their trash ids, and where they were. */
    class Trash(val ids: List<String>, val originals: List<Path>) : UndoAction() {
        override fun reverseJobs(): List<FileJob> = listOf(RestoreTrashJob(ids))

        override fun describe(context: Context): String =
            context.getString(R.string.undo_trash_format, ids.size)
    }

    /** Items taken out of the trash again, now at [paths]. */
    class Restore(val paths: List<Path>) : UndoAction() {
        override fun reverseJobs(): List<FileJob> = listOf(TrashFileJob(paths))

        override fun describe(context: Context): String =
            context.getString(R.string.undo_restore_format, paths.size)
    }
}

/**
 * The undo and redo stacks of Ctrl+Z / Ctrl+Y, in memory only (gone when the app process ends). Jobs
 * report what they did through [record]; undoing starts the reversing jobs with the mode [UndoMode.UNDONE],
 * so what they report lands on the redo stack, and the other way round.
 */
object UndoJournal {
    private const val MAX_SIZE = 50

    /** Whether there is something to undo and to redo, for the toolbar icons. */
    class State(val canUndo: Boolean, val canRedo: Boolean)

    val stateLiveData = androidx.lifecycle.MutableLiveData(State(false, false))

    private fun publish() {
        stateLiveData.postValue(State(undoStack.isNotEmpty(), redoStack.isNotEmpty()))
    }

    private val undoStack = ArrayDeque<UndoAction>()
    private val redoStack = ArrayDeque<UndoAction>()

    @Synchronized
    fun record(action: UndoAction, mode: UndoMode) {
        when (mode) {
            UndoMode.NEW -> {
                push(undoStack, action)
                redoStack.clear()
            }
            UndoMode.UNDONE -> push(redoStack, action)
            UndoMode.REDONE -> push(undoStack, action)
        }
        publish()
    }

    private fun push(stack: ArrayDeque<UndoAction>, action: UndoAction) {
        stack.addLast(action)
        while (stack.size > MAX_SIZE) {
            stack.removeFirst()
        }
    }

    /** Takes back the last action. Returns false if there is none. Call on the main thread. */
    fun undo(context: Context): Boolean = reverse(context, undoStack, UndoMode.UNDONE, R.string.undo_undoing_format)

    fun redo(context: Context): Boolean = reverse(context, redoStack, UndoMode.REDONE, R.string.undo_redoing_format)

    private fun reverse(
        context: Context,
        stack: ArrayDeque<UndoAction>,
        mode: UndoMode,
        messageRes: Int
    ): Boolean {
        val action = synchronized(this) { stack.removeLastOrNull().also { publish() } }
            ?: return false
        val jobs = action.reverseJobs()
        context.showToast(context.getString(messageRes, action.describe(context)))
        for (job in jobs) {
            job.undoMode = mode
            FileJobService.start(job, context)
        }
        return true
    }
}
