/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.sevenzip

import java.io.Closeable
import java.io.IOException
import java.io.InterruptedIOException
import java8.nio.file.Path
import me.zhanghai.android.files.provider.archive.archiver.ArchiveCreateOptions
import me.zhanghai.android.files.provider.common.newByteChannel

/** Creates zip and 7z archives with 7-Zip. */
object SevenZipArchiveWriter {
    /** Something that goes into the archive. [file] is null for data that is made up (a symbolic link). */
    class Item(
        val file: Path?,
        /** Relative, with `/`. */
        val entryName: String,
        val isDirectory: Boolean,
        val size: Long,
        /** In 100 ns ticks since 1601, or 0. */
        val modifiedTicks: Long,
        /** Unix mode, or 0 when unknown. */
        val mode: Int,
        val symbolicLinkTarget: String? = null
    ) {
        val isSymbolicLink: Boolean
            get() = symbolicLinkTarget != null

        private val linkData: ByteArray? = symbolicLinkTarget?.toByteArray()

        /** What 7-Zip is told to be the size. */
        val dataSize: Long
            get() = linkData?.size?.toLong() ?: size

        internal fun openData(): SevenZipArchiveReader.ChannelInput =
            if (linkData != null) {
                SevenZipArchiveReader.ChannelInput(MemoryChannel(linkData))
            } else {
                SevenZipArchiveReader.ChannelInput(file!!.newByteChannel())
            }
    }

    interface Listener {
        /** [delta] more bytes of the sources are done. May run on a thread of 7-Zip; may block to pause. */
        @Throws(IOException::class)
        fun onProgress(delta: Long)

        fun onItemStarted(item: Item) {}

        fun onItemFinished(item: Item) {}

        /** Checked often; true stops the creation with an [InterruptedIOException]. */
        fun isCancelled(): Boolean
    }

    private const val FILE_ATTRIBUTE_DIRECTORY = 0x10
    private const val FILE_ATTRIBUTE_ARCHIVE = 0x20
    private const val FILE_ATTRIBUTE_UNIX_EXTENSION = 0x8000

    /** The attributes 7-Zip stores: Windows bits, plus the Unix mode in the upper half. */
    fun attributesOf(item: Item): Int {
        var attributes = if (item.isDirectory) FILE_ATTRIBUTE_DIRECTORY else FILE_ATTRIBUTE_ARCHIVE
        if (item.mode != 0) {
            attributes = attributes or FILE_ATTRIBUTE_UNIX_EXTENSION or (item.mode shl 16)
        }
        return attributes
    }

    @Throws(IOException::class)
    fun create(
        output: SevenZipSeekableOutput,
        options: ArchiveCreateOptions,
        items: List<Item>,
        listener: Listener
    ) {
        val formatName = requireNotNull(options.format.sevenZipName) { "${options.format} is not a 7-Zip format" }
        val properties = options.sevenZipProperties()
        val source = Source(items, listener)
        val callbacks = object : SevenZipCallbacks {
            private var completed = 0L

            override fun password(): String? = options.password

            override fun progress(completed: Long, total: Long): Boolean {
                val delta = completed - this.completed
                this.completed = completed
                if (delta > 0) {
                    listener.onProgress(delta)
                }
                return !listener.isCancelled()
            }

            override fun openVolume(name: String): SevenZipInput? = null
        }
        try {
            SevenZipNative.create(
                formatName, output, source, properties.keys.toTypedArray(), properties.values.toTypedArray(),
                options.password, callbacks
            )
        } catch (e: SevenZipException) {
            if (e.code == SevenZipNative.ERROR_CANCELLED || listener.isCancelled()) {
                throw InterruptedIOException(e.message).apply { initCause(e) }
            }
            throw e
        } finally {
            source.close()
        }
    }

    private class Source(
        private val items: List<Item>,
        private val listener: Listener
    ) : SevenZipUpdateSource, Closeable {
        private val opened = mutableMapOf<Int, SevenZipArchiveReader.ChannelInput>()

        override fun itemCount(): Int = items.size

        override fun path(index: Int): String = items[index].entryName

        override fun isDirectory(index: Int): Boolean = items[index].isDirectory

        override fun size(index: Int): Long = items[index].dataSize

        override fun modifiedTime(index: Int): Long = items[index].modifiedTicks

        override fun attributes(index: Int): Int = attributesOf(items[index])

        override fun openItem(index: Int): SevenZipInput {
            val item = items[index]
            listener.onItemStarted(item)
            val input = item.openData()
            synchronized(opened) { opened[index] = input }
            return input
        }

        override fun closeItem(index: Int, result: Int) {
            synchronized(opened) { opened.remove(index) }?.close()
            if (result != SevenZipNative.RESULT_OK) {
                throw IOException("7-Zip could not add ${items[index].entryName} (result $result)")
            }
            listener.onItemFinished(items[index])
        }

        override fun close() {
            synchronized(opened) {
                opened.values.forEach {
                    try {
                        it.close()
                    } catch (_: IOException) {
                    }
                }
                opened.clear()
            }
        }
    }

    /** A fixed byte array as a read-only channel. */
    private class MemoryChannel(private val data: ByteArray) : java8.nio.channels.SeekableByteChannel {
        private var position = 0
        private var open = true

        override fun isOpen() = open
        override fun close() {
            open = false
        }

        override fun position(): Long = position.toLong()

        override fun position(newPosition: Long): java8.nio.channels.SeekableByteChannel {
            position = newPosition.toInt()
            return this
        }

        override fun size(): Long = data.size.toLong()

        override fun read(dst: java.nio.ByteBuffer): Int {
            if (position >= data.size) return -1
            val count = minOf(dst.remaining(), data.size - position)
            dst.put(data, position, count)
            position += count
            return count
        }

        override fun write(src: java.nio.ByteBuffer): Int = throw java.nio.channels.NonWritableChannelException()

        override fun truncate(size: Long): java8.nio.channels.SeekableByteChannel =
            throw java.nio.channels.NonWritableChannelException()
    }
}
