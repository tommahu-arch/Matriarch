/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.archiver

import java.io.IOException
import java.nio.ByteBuffer
import java8.nio.channels.SeekableByteChannel
import me.zhanghai.android.files.provider.archive.sevenzip.SevenZipSeekableOutput

/** Creates, opens and removes the files of a split archive ("name.7z.001", ".002", ...). */
interface VolumeStore {
    /** Opens volume [index] (0 based) for reading and writing; [create] if it may not exist yet. */
    @Throws(IOException::class)
    fun open(index: Int, create: Boolean): SeekableByteChannel

    @Throws(IOException::class)
    fun delete(index: Int)
}

/**
 * One archive spread over files of [volumeSize] bytes, as 7-Zip's volumes are: the same bytes as the whole archive,
 * cut every [volumeSize]. It is seekable, because 7z and zip go back to write their headers; volumes are opened as
 * needed and only a few stay open.
 */
class SplitSeekableChannel(
    private val volumeSize: Long,
    private val store: VolumeStore
) : SeekableByteChannel, SevenZipSeekableOutput {
    private val open = object : LinkedHashMap<Int, SeekableByteChannel>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, SeekableByteChannel>): Boolean {
            if (size > MAX_OPEN) {
                try {
                    eldest.value.close()
                } catch (_: IOException) {
                }
                return true
            }
            return false
        }
    }
    private val created = mutableSetOf<Int>()
    private var position = 0L
    private var size = 0L
    private var isOpen = true

    init {
        require(volumeSize > 0) { "volumeSize $volumeSize" }
    }

    /** How many volumes hold data now. */
    val volumeCount: Int
        get() = if (size == 0L) 0 else ((size - 1) / volumeSize).toInt() + 1

    private fun volume(index: Int, create: Boolean): SeekableByteChannel {
        open[index]?.let { return it }
        val channel = store.open(index, create && index !in created)
        created += index
        open[index] = channel
        return channel
    }

    override fun isOpen(): Boolean = isOpen

    override fun close() {
        if (!isOpen) {
            return
        }
        isOpen = false
        var failure: IOException? = null
        for (channel in open.values) {
            try {
                channel.close()
            } catch (e: IOException) {
                if (failure == null) failure = e
            }
        }
        open.clear()
        failure?.let { throw it }
    }

    override fun position(): Long = position

    override fun position(newPosition: Long): SeekableByteChannel {
        require(newPosition >= 0)
        position = newPosition
        return this
    }

    override fun size(): Long = size

    override fun write(src: ByteBuffer): Int {
        check(isOpen) { "closed" }
        var written = 0
        while (src.hasRemaining()) {
            val index = (position / volumeSize).toInt()
            val offset = position % volumeSize
            val count = minOf(src.remaining().toLong(), volumeSize - offset).toInt()
            val channel = volume(index, true)
            channel.position(offset)
            val slice = src.duplicate().apply { limit(src.position() + count) }
            while (slice.hasRemaining()) {
                channel.write(slice)
            }
            src.position(src.position() + count)
            position += count
            written += count
        }
        if (position > size) {
            size = position
        }
        return written
    }

    override fun read(dst: ByteBuffer): Int {
        check(isOpen) { "closed" }
        if (position >= size) {
            return -1
        }
        var total = 0
        while (dst.hasRemaining() && position < size) {
            val index = (position / volumeSize).toInt()
            val offset = position % volumeSize
            val count = minOf(dst.remaining().toLong(), volumeSize - offset, size - position).toInt()
            val channel = volume(index, false)
            channel.position(offset)
            val slice = dst.duplicate().apply { limit(dst.position() + count) }
            var read = 0
            while (slice.hasRemaining()) {
                val n = channel.read(slice)
                if (n < 0) break
                read += n
            }
            if (read == 0) break
            dst.position(dst.position() + read)
            position += read
            total += read
        }
        return if (total == 0) -1 else total
    }

    override fun truncate(newSize: Long): SeekableByteChannel {
        require(newSize >= 0)
        check(isOpen) { "closed" }
        if (newSize >= size) {
            return this
        }
        val oldCount = volumeCount
        size = newSize
        val newCount = volumeCount
        for (index in newCount until oldCount) {
            open.remove(index)?.close()
            store.delete(index)
            created -= index
        }
        if (newCount > 0) {
            val last = newCount - 1
            val length = newSize - last * volumeSize
            volume(last, false).truncate(length)
        }
        if (position > size) {
            position = size
        }
        return this
    }

    // SevenZipSeekableOutput

    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        write(ByteBuffer.wrap(buffer, offset, length))
    }

    override fun seek(offset: Long, origin: Int): Long {
        val target = when (origin) {
            0 -> offset
            1 -> position + offset
            else -> size + offset
        }
        require(target >= 0) { "negative position $target" }
        position = target
        return target
    }

    override fun setSize(size: Long) {
        // Growing happens by writing, so only shrinking needs work.
        if (size < this.size) {
            truncate(size)
        }
    }

    private companion object {
        const val MAX_OPEN = 4
    }
}
