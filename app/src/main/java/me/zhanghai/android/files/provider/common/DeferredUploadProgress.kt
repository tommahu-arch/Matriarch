/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.common

/**
 * Progress of a copy to storage that cannot be written as a stream (pCloud): the data first goes to
 * a temporary file, and the real upload starts only when the output is closed. The two phases
 * count as half of the work each, so the progress and the transfer speed shown follow what really
 * crosses the network and not just the write to the temporary file.
 *
 * The copy sets [current] on its thread around the close of the output; the upload reads it there.
 */
class DeferredUploadProgress(
    private val listener: ((Long) -> Unit)?,
    private val totalSize: Long,
    /** The data is already cached (an upload that is sent again): there is no first phase. */
    alreadyCached: Boolean = false
) {
    /** Set when the copy was cancelled or failed: the upload must not start. */
    @Volatile
    var isAborted = false
        private set

    fun abort() {
        isAborted = true
    }

    private val phases = TransferPhase.current.get()

    init {
        if (!alreadyCached) {
            phases?.onPhase(1, 0, totalSize)
        }
    }

    private var written = if (alreadyCached) totalSize else 0L
    private var sent = 0L
    private var reported = 0L

    /** For the loop that writes the temporary file; gets the bytes written since its last call. */
    val writeListener: (Long) -> Unit = { delta ->
        synchronized(this) {
            val before = written
            written = minOf(written + delta, totalSize)
            report()
            phases?.onPhase(1, written - before, totalSize)
        }
    }

    /** The upload is about to start: the second phase begins. */
    fun onUploadStart() {
        phases?.onPhase(2, 0, totalSize)
    }

    /** For the upload: [delta] more bytes have been sent. */
    fun onSent(delta: Long) {
        synchronized(this) {
            val before = sent
            sent = minOf(sent + delta, totalSize)
            report()
            phases?.onPhase(2, sent - before, totalSize)
        }
    }

    /** Whatever rounding or an upload retry left over, once the whole thing has succeeded. */
    fun finish() {
        synchronized(this) {
            if (reported < totalSize) {
                listener?.invoke(totalSize - reported)
                reported = totalSize
            }
        }
    }

    private fun report() {
        val total = (written + sent) / 2
        if (total > reported) {
            listener?.invoke(total - reported)
            reported = total
        }
    }

    companion object {
        val current = ThreadLocal<DeferredUploadProgress?>()
    }
}
