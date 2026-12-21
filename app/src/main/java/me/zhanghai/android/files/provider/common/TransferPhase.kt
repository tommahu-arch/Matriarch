/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.common

/**
 * Lets a copy that has two separate stages (pCloud: first the data is cached in a temporary file,
 * then it is uploaded) tell the file job which stage it is in and how far, so that the
 * notification can show each stage from 0 to 100% with its own speed. The job sets [current] on
 * the thread that runs the copy; the copy reads it on that same thread.
 */
fun interface TransferPhase {
    /**
     * [phase] is 1 (caching) or 2 (copying); [delta] more bytes of this phase are done, of
     * [total] for this file. A call with a delta of 0 announces the start of the phase.
     */
    fun onPhase(phase: Int, delta: Long, total: Long)

    companion object {
        val current = ThreadLocal<TransferPhase?>()
    }
}
