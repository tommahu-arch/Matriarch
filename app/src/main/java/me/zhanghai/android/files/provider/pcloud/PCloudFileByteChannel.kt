/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.provider.common.AbstractFileByteChannel

/**
 * Reading asks the server for ranges. Writing, which is only possible for a new or truncated file,
 * goes to a temporary file that is uploaded when the channel is closed, as pCloud cannot write into
 * the middle of a file.
 */
internal class PCloudFileByteChannel(
    private val path: PCloudPath,
    private val writable: Boolean
) : AbstractFileByteChannel(false) {
    private val tempFile: File? = if (writable) PCloudTempFiles.create() else null
    private val randomAccessFile = try {
        tempFile?.let { RandomAccessFile(it, "rw") }
    } catch (e: IOException) {
        // The channel will never exist to be closed, so nothing else would remove the file.
        tempFile?.let { PCloudTempFiles.wipe(it) }
        throw e
    }

    @Throws(IOException::class)
    override fun onRead(position: Long, size: Int): ByteBuffer {
        if (randomAccessFile != null) {
            val buffer = ByteArray(size)
            randomAccessFile.seek(position)
            val read = randomAccessFile.read(buffer)
            return ByteBuffer.wrap(buffer, 0, maxOf(read, 0))
        }
        return ByteBuffer.wrap(PCloudClient.readRange(path, position, size))
    }

    // SHA-1 of the data as it is written, while the writes come one after the other, as copies do;
    // otherwise it is worked out from the file afterwards.
    private val writtenDigest = java.security.MessageDigest.getInstance("SHA-1")
    private var writtenEnd = 0L
    private var isSequential = true

    @Throws(IOException::class)
    override fun onWrite(position: Long, source: ByteBuffer) {
        val file = randomAccessFile ?: throw IOException("Channel is not writable")
        file.seek(position)
        val offset = source.arrayOffset() + source.position()
        val length = source.remaining()
        file.write(source.array(), offset, length)
        if (isSequential && position == writtenEnd) {
            writtenDigest.update(source.array(), offset, length)
            writtenEnd += length
        } else {
            isSequential = false
        }
    }

    @Throws(IOException::class)
    override fun onTruncate(size: Long) {
        val file = randomAccessFile ?: throw IOException("Channel is not writable")
        if (size < file.length()) {
            file.setLength(size)
            isSequential = false
        }
    }

    @Throws(IOException::class)
    override fun onSize(): Long = randomAccessFile?.length() ?: PCloudClient.stat(path).size

    @Throws(IOException::class)
    override fun onClose() {
        if (randomAccessFile == null || tempFile == null) {
            return
        }
        var journalId: String? = null
        try {
            randomAccessFile.close()
            PCloudTempFiles.checkMayUpload()
            val sha1 = if (isSequential && writtenEnd == tempFile.length()) {
                PCloudTempFiles.hex(writtenDigest.digest())
            } else {
                PCloudTempFiles.sha1(tempFile)
            }
            // The data is whole: from here on a kill leaves it for the "upload again" offer.
            journalId = PCloudUploadJournal.default.begin(
                tempFile.name, path.toUri().toString(), path.fileName.toString(), tempFile.length(), sha1
            )
            PCloudClient.upload(path, tempFile, sha1)
        } finally {
            journalId?.let { PCloudUploadJournal.default.remove(it) }
            PCloudTempFiles.wipe(tempFile)
        }
    }
}
