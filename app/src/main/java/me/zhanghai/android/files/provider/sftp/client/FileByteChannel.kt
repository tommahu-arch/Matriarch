/*
 * Copyright (c) 2021 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.sftp.client

import me.zhanghai.android.files.provider.common.AbstractFileByteChannel
import me.zhanghai.android.files.provider.common.EMPTY
import me.zhanghai.android.files.provider.common.asFuture
import me.zhanghai.android.files.provider.common.map
import me.zhanghai.android.files.util.closeSafe
import me.zhanghai.android.files.util.findCauseByClass
import net.schmizz.concurrent.Promise
import net.schmizz.sshj.sftp.PacketType
import net.schmizz.sshj.sftp.RemoteFile
import net.schmizz.sshj.sftp.RemoteFileAccessor
import net.schmizz.sshj.sftp.Response
import net.schmizz.sshj.sftp.SFTPException
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.AsynchronousCloseException
import java.nio.channels.ClosedByInterruptException
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

class FileByteChannel(
    private val file: RemoteFile,
    isAppend: Boolean
) : AbstractFileByteChannel(isAppend) {
    override fun onReadAsync(position: Long, size: Int, timeoutMillis: Long): Future<ByteBuffer> {
        // One SFTP read waits for a whole network round trip, and servers answer with at most
        // 32 to 256 KiB, so ask for the block in many small requests at once, like OpenSSH's sftp
        // does, and put the answers together in order. The first short answer ends the block (the
        // end of the file, or a server that returns less); the next block then starts after it.
        val pieces = ArrayList<Future<ByteBuffer>>()
        var offset = 0
        while (offset < size) {
            val length = (size - offset).coerceAtMost(READ_REQUEST_SIZE)
            pieces += readPiece(position + offset, length)
            offset += length
        }
        return object : Future<ByteBuffer> {
            private var cancelled = false

            override fun cancel(mayInterruptIfRunning: Boolean): Boolean {
                cancelled = true
                pieces.forEach { it.cancel(mayInterruptIfRunning) }
                return true
            }

            override fun isCancelled(): Boolean = cancelled

            override fun isDone(): Boolean = pieces.all { it.isDone }

            override fun get(): ByteBuffer = join { it.get() }

            override fun get(timeout: Long, unit: TimeUnit): ByteBuffer {
                val deadline = System.nanoTime() + unit.toNanos(timeout)
                return join {
                    it.get((deadline - System.nanoTime()).coerceAtLeast(0), TimeUnit.NANOSECONDS)
                }
            }

            private inline fun join(get: (Future<ByteBuffer>) -> ByteBuffer): ByteBuffer {
                if (cancelled) {
                    throw CancellationException()
                }
                val result = ByteBuffer.allocate(size)
                for ((index, piece) in pieces.withIndex()) {
                    val data = get(piece)
                    val expected = if (index == pieces.lastIndex) {
                        size - index * READ_REQUEST_SIZE
                    } else {
                        READ_REQUEST_SIZE
                    }
                    val received = data.remaining()
                    result.put(data)
                    if (received < expected) {
                        break
                    }
                }
                result.flip()
                return result
            }
        }
    }

    private fun readPiece(position: Long, size: Int): Future<ByteBuffer> =
        try {
            RemoteFileAccessor.asyncRead(file, position, size)
        } catch (e: IOException) {
            throw e.maybeToSpecificException()
        }
            .asFuture()
            .map(
                { response ->
                    val dataLength: Int
                    when (response.type) {
                        PacketType.STATUS -> {
                            response.ensureStatusIs(Response.StatusCode.EOF)
                            return@map ByteBuffer::class.EMPTY
                        }
                        PacketType.DATA -> {
                            dataLength = response.readUInt32AsInt()
                        }
                        else -> throw SFTPException("Unexpected packet type ${response.type}")
                    }
                    if (dataLength == 0) {
                        return@map ByteBuffer::class.EMPTY
                    }
                    val length = dataLength.coerceAtMost(size)
                    ByteBuffer.wrap(response.array(), response.rpos(), length)
                }, { e ->
                    ((e as? ExecutionException)?.cause as? IOException)?.maybeToSpecificException()
                        ?.let { ExecutionException(it) } ?: e
                }
            )

    @Throws(IOException::class)
    override fun onWrite(position: Long, source: ByteBuffer) {
        // I don't think we are using native or read-only ByteBuffer, so just call array() here.
        // SSHJ's RemoteFile.write() waits for the server's answer to every request, which limits
        // the speed to one request per network round trip. Instead send the data in pieces and
        // keep several requests in flight, like OpenSSH's sftp does; the answers are checked in
        // order, and the rest when the file is closed or its size is asked for.
        try {
            val array = source.array()
            var offset = source.arrayOffset() + source.position()
            var remaining = source.remaining()
            var filePosition = position
            while (remaining > 0) {
                val length = remaining.coerceAtMost(WRITE_REQUEST_SIZE)
                // The request copies the data, so the caller may reuse its buffer afterwards.
                pendingWrites += RemoteFileAccessor.asyncWrite(
                    file, filePosition, array, offset, length
                )
                if (pendingWrites.size >= MAX_PENDING_WRITES) {
                    awaitOldestWrite()
                }
                offset += length
                filePosition += length
                remaining -= length
            }
        } catch (e: IOException) {
            abandonPendingWrites()
            throw e.maybeToSpecificException()
        }
        source.position(source.limit())
    }

    private val pendingWrites = ArrayDeque<Promise<Response, SFTPException>>()

    @Throws(IOException::class)
    private fun awaitOldestWrite() {
        RemoteFileAccessor.checkWriteResponse(file, pendingWrites.removeFirst())
    }

    @Throws(IOException::class)
    private fun awaitPendingWrites() {
        try {
            while (pendingWrites.isNotEmpty()) {
                awaitOldestWrite()
            }
        } catch (e: IOException) {
            abandonPendingWrites()
            throw e.maybeToSpecificException()
        }
    }

    private fun abandonPendingWrites() {
        pendingWrites.clear()
    }

    @Throws(IOException::class)
    override fun onTruncate(size: Long) {
        awaitPendingWrites()
        try {
            file.setLength(size)
        } catch (e: IOException) {
            throw e.maybeToSpecificException()
        }
    }

    @Throws(IOException::class)
    override fun onSize(): Long {
        awaitPendingWrites()
        return try {
            file.length()
        } catch (e: IOException) {
            throw e.maybeToSpecificException()
        }
    }

    private fun IOException.maybeToSpecificException(): IOException =
        when {
            this is SFTPException && statusCode == Response.StatusCode.INVALID_HANDLE -> {
                setClosed()
                AsynchronousCloseException().apply { initCause(this@maybeToSpecificException) }
            }
            findCauseByClass<InterruptedException>() != null -> {
                closeSafe()
                ClosedByInterruptException().apply { initCause(this@maybeToSpecificException) }
            }
            else -> this
        }

    @Throws(IOException::class)
    override fun onClose() {
        try {
            awaitPendingWrites()
        } catch (e: IOException) {
            file.closeSafe()
            throw e
        }
        try {
            file.close()
        } catch (e: SFTPException) {
            // NO_SUCH_FILE is returned when canceling an in-progress copy to SFTP server.
            if (e.statusCode != Response.StatusCode.NO_SUCH_FILE) {
                throw e
            }
        }
    }

    companion object {
        // What OpenSSH's sftp uses: 64 requests of 32 KiB in flight.
        private const val READ_REQUEST_SIZE = 32 * 1024
        private const val WRITE_REQUEST_SIZE = 32 * 1024
        private const val MAX_PENDING_WRITES = 64
    }
}
