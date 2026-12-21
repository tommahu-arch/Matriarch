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

    @Throws(IOException::class)
    override fun onWrite(position: Long, source: ByteBuffer) {
        val file = randomAccessFile ?: throw IOException("Channel is not writable")
        file.seek(position)
        file.write(source.array(), source.arrayOffset() + source.position(), source.remaining())
    }

    @Throws(IOException::class)
    override fun onTruncate(size: Long) {
        val file = randomAccessFile ?: throw IOException("Channel is not writable")
        if (size < file.length()) {
            file.setLength(size)
        }
    }

    @Throws(IOException::class)
    override fun onSize(): Long = randomAccessFile?.length() ?: PCloudClient.stat(path).size

    @Throws(IOException::class)
    override fun onClose() {
        if (randomAccessFile == null || tempFile == null) {
            return
        }
        try {
            randomAccessFile.close()
            PCloudTempFiles.checkMayUpload()
            PCloudClient.upload(path, tempFile)
        } finally {
            PCloudTempFiles.wipe(tempFile)
        }
    }
}
