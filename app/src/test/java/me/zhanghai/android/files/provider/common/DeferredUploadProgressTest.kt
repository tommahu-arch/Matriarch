/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeferredUploadProgressTest {
    @Test
    fun writeAndUploadEachCountHalf() {
        var total = 0L
        val progress = DeferredUploadProgress({ total += it }, 1000)
        progress.writeListener(1000)
        assertEquals(500, total)
        progress.onSent(500)
        assertEquals(750, total)
        progress.onSent(500)
        progress.finish()
        assertEquals(1000, total)
    }

    @Test
    fun neverExceedsTheTotalAndFinishCompletesRounding() {
        var total = 0L
        val progress = DeferredUploadProgress({ total += it }, 7)
        progress.writeListener(100)
        progress.onSent(3)
        progress.onSent(100)
        assertTrue(total <= 7)
        progress.finish()
        assertEquals(7, total)
    }

    @Test
    fun workWithoutAListenerAndAbort() {
        val progress = DeferredUploadProgress(null, 10)
        progress.writeListener(10)
        progress.onSent(10)
        progress.finish()
        assertFalse(progress.isAborted)
        progress.abort()
        assertTrue(progress.isAborted)
    }
}
