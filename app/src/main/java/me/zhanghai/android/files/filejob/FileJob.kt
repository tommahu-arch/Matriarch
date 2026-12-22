/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filejob

import me.zhanghai.android.files.util.showToast
import java.io.IOException
import java.io.InterruptedIOException
import java.util.Random

abstract class FileJob {
    val id = Random().nextInt()

    internal lateinit var service: FileJobService
        private set

    /** Where what this job did is recorded for undo: set when the job is itself an undo or a redo. */
    var undoMode = me.zhanghai.android.files.undo.UndoMode.NEW

    private val pauseLock = Object()

    @Volatile
    var isPaused = false
        private set

    /** Called from the notification's buttons; the job stops at its next progress report. */
    fun setPaused(paused: Boolean) {
        synchronized(pauseLock) {
            isPaused = paused
            pauseLock.notifyAll()
        }
    }

    /**
     * Blocks the job's thread while it is paused, and returns how long that took (0 if it was
     * not paused). [onPaused] runs first, to show the paused state. Cancelling ends the wait.
     */
    @Throws(InterruptedIOException::class)
    internal fun waitWhilePaused(onPaused: () -> Unit): Long {
        if (!isPaused) {
            return 0
        }
        val start = android.os.SystemClock.elapsedRealtime()
        onPaused()
        synchronized(pauseLock) {
            while (isPaused) {
                try {
                    pauseLock.wait()
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException()
                }
            }
        }
        return android.os.SystemClock.elapsedRealtime() - start
    }

    fun runOn(service: FileJobService) {
        this.service = service
        try {
            run()
            // TODO: Toast
        } catch (e: InterruptedIOException) {
            // TODO
            e.printStackTrace()
        } catch (e: Exception) {
            e.printStackTrace()
            service.showToast(e.toString())
        } finally {
            service.notificationManager.cancel(id)
        }
    }

    @Throws(IOException::class)
    protected abstract fun run()
}
