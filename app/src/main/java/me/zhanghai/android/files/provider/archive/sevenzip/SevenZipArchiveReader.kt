/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.sevenzip

import android.system.OsConstants
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.nio.ByteBuffer
import java.time.Instant
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java8.nio.channels.SeekableByteChannel
import java8.nio.file.FileSystemException
import java8.nio.file.Path
import java8.nio.file.attribute.FileTime
import me.zhanghai.android.files.provider.archive.ArchivePasswordRequiredException
import me.zhanghai.android.files.provider.archive.archiver.ReadArchive
import me.zhanghai.android.files.provider.common.PosixFileMode
import me.zhanghai.android.files.provider.common.PosixFileType
import me.zhanghai.android.files.provider.common.newByteChannel

/**
 * Reads archives with 7-Zip (see `sevenzip/`) for the formats libarchive cannot read, and encrypted 7z. Used by
 * `ArchiveReader` for the files [handles] accepts.
 */
object SevenZipArchiveReader {
    // Formats that 7-Zip reads and libarchive does not (or, for 7z, not with passwords or all methods).
    private val extensions = setOf(
        "7z", "wim", "swm", "esd", "squashfs", "sqfs", "cramfs", "arj", "chm", "xar", "dmg",
        // Read by libarchive too, but 7-Zip also does multi-volume CAB, UDF and the odd variants; libarchive is
        // the fallback (see ArchiveReader).
        "iso", "cab", "vhd", "vhdx", "msi",
        // Installers: NSIS and self-extracting archives.
        "exe"
    )

    /** The first volume of a split archive: `name.7z.001`, `name.zip.001`, `name.001`. */
    private val firstVolume = Regex("""\.0{2,}1$""")

    private const val UNIX_EXTENSION = 0x8000L

    /** Whether the native libraries are there (they are built for some ABIs only, see sevenzip/build.sh). */
    val isAvailable: Boolean by lazy {
        try {
            SevenZipNative.formats()
            true
        } catch (t: Throwable) {
            false
        }
    }

    fun handles(file: Path): Boolean {
        val name = file.fileName?.toString() ?: return false
        return handles(name) || isSplitZip(file, name)
    }

    /** The last volume of an Info-ZIP split archive: `name.zip` with `name.z01` beside it. */
    private fun isSplitZip(file: Path, name: String): Boolean {
        if (!isAvailable || !name.endsWith(".zip", ignoreCase = true)) {
            return false
        }
        return try {
            java8.nio.file.Files.exists(file.resolveSibling(name.dropLast(4) + (if (name.endsWith(".ZIP")) ".Z01" else ".z01")))
        } catch (e: Exception) {
            false
        }
    }

    fun handles(fileName: String): Boolean {
        val name = fileName.lowercase()
        return (name.substringAfterLast('.', "") in extensions || firstVolume.containsMatchIn(name)) && isAvailable
    }

    @Throws(IOException::class)
    fun readEntries(file: Path, passwords: List<String>): List<ReadArchive.Entry> =
        open(file, passwords).use { archive ->
            val handle = archive.handle
            val fallbackName = file.fileName?.toString().orEmpty().substringBeforeLast('.')
            List(SevenZipNative.itemCount(handle)) { index -> readEntry(handle, index, fallbackName) }
        }

    @Throws(IOException::class)
    fun newInputStream(file: Path, passwords: List<String>, entry: ReadArchive.Entry): InputStream? {
        if (entry.sevenZipIndex < 0) {
            return null
        }
        return EntryInputStream(file, passwords, entry)
    }

    /**
     * Reads every byte of the archive and checks the checksums. Returns the paths of the entries that failed (none
     * when the archive is good). [progress] gets the bytes done and returns false to stop (an
     * [InterruptedIOException] is then thrown).
     */
    @Throws(IOException::class)
    fun verify(file: Path, passwords: List<String>, progress: (Long) -> Boolean): List<String> {
        open(file, passwords, null) { completed, _ -> progress(completed) }.use { archive ->
            val handle = archive.handle
            val failed = mutableListOf<String>()
            val sink = object : SevenZipExtractSink {
                override fun openItem(index: Int): SevenZipOutput? = null

                override fun closeItem(index: Int, result: Int) {
                    if (result != SevenZipNative.RESULT_OK) {
                        failed += SevenZipNative.itemString(handle, index, SevenZipNative.PROP_PATH) ?: "#$index"
                    }
                }
            }
            try {
                SevenZipNative.extract(handle, null, true, sink)
            } catch (e: SevenZipException) {
                throw e.toFileSystemException(file)
            }
            return failed
        }
    }

    private fun readEntry(handle: Long, index: Int, fallbackName: String): ReadArchive.Entry {
        fun long(propId: Int) = SevenZipNative.itemLong(handle, index, propId)
        val name = SevenZipNative.itemString(handle, index, SevenZipNative.PROP_PATH)
            ?.replace('\\', '/')?.trimEnd('/')?.ifEmpty { null } ?: fallbackName
        val attributes = long(SevenZipNative.PROP_ATTRIBUTE)
        val posix = long(SevenZipNative.PROP_POSIX_ATTRIBUTE)
        val unixMode = when {
            posix != SevenZipNative.UNDEFINED && posix != 0L -> posix.toInt()
            attributes != SevenZipNative.UNDEFINED && attributes and UNIX_EXTENSION != 0L ->
                (attributes ushr 16).toInt()
            else -> null
        }
        val isDirectory = long(SevenZipNative.PROP_IS_DIR) == 1L ||
            (attributes != SevenZipNative.UNDEFINED && attributes and 0x10L != 0L)
        var type = if (isDirectory) PosixFileType.DIRECTORY else PosixFileType.REGULAR_FILE
        if (unixMode != null && unixMode and OsConstants.S_IFMT != 0) {
            type = try {
                PosixFileType.fromMode(unixMode)
            } catch (e: Exception) {
                type
            }
        }
        if (isDirectory) {
            type = PosixFileType.DIRECTORY
        }
        val mode = when {
            unixMode != null -> PosixFileMode.fromInt(unixMode)
            type == PosixFileType.DIRECTORY -> PosixFileMode.DIRECTORY_DEFAULT
            else -> PosixFileMode.FILE_DEFAULT
        }
        val size = long(SevenZipNative.PROP_SIZE).let { if (it == SevenZipNative.UNDEFINED || it < 0) 0 else it }
        return ReadArchive.Entry(
            name, long(SevenZipNative.PROP_ENCRYPTED) == 1L,
            fileTime(long(SevenZipNative.PROP_MODIFICATION_TIME)),
            fileTime(long(SevenZipNative.PROP_ACCESS_TIME)),
            fileTime(long(SevenZipNative.PROP_CREATION_TIME)),
            type, size, null, null, mode,
            if (type == PosixFileType.SYMBOLIC_LINK) {
                SevenZipNative.itemString(handle, index, SevenZipNative.PROP_SYMLINK)
            } else {
                null
            },
            index
        )
    }

    /** 7-Zip's times are 100 ns ticks since 1601-01-01. */
    private fun fileTime(ticks: Long): FileTime? {
        if (ticks == SevenZipNative.UNDEFINED || ticks <= 0) {
            return null
        }
        val seconds = Math.floorDiv(ticks, 10_000_000L) - 11_644_473_600L
        val nanos = Math.floorMod(ticks, 10_000_000L) * 100
        return FileTime.from(Instant.ofEpochSecond(seconds, nanos))
    }

    // ---------------------------------------------------------------------------------------------------------

    /** An open archive; [close] frees the handle and the files under it. */
    class OpenArchive internal constructor(
        val handle: Long,
        private val input: ChannelInput,
        private val callbacks: ArchiveCallbacks
    ) : Closeable {
        override fun close() {
            try {
                SevenZipNative.close(handle)
            } finally {
                callbacks.close()
                input.close()
            }
        }
    }

    /**
     * Opens [file], trying the stored [passwords], newest first. Throws [ArchivePasswordRequiredException] if the
     * archive needs one that is not there.
     */
    @Throws(IOException::class)
    fun open(
        file: Path,
        passwords: List<String>,
        cancelled: AtomicBoolean? = null,
        onProgress: ((Long, Long) -> Boolean)? = null
    ): OpenArchive {
        val candidates: List<String?> = if (passwords.isEmpty()) listOf(null) else passwords.asReversed()
        var lastFailure: SevenZipException? = null
        for (password in candidates) {
            try {
                return openWith(file, password, cancelled, onProgress)
            } catch (e: SevenZipException) {
                when (e.code) {
                    SevenZipNative.ERROR_NEED_PASSWORD, SevenZipNative.ERROR_WRONG_PASSWORD -> lastFailure = e
                    else -> throw e.toFileSystemException(file)
                }
            }
        }
        throw ArchivePasswordRequiredException(file, lastFailure?.message).apply { initCause(lastFailure) }
    }

    @Throws(IOException::class)
    private fun openWith(
        file: Path,
        password: String?,
        cancelled: AtomicBoolean?,
        onProgress: ((Long, Long) -> Boolean)?
    ): OpenArchive {
        val input = ChannelInput(file.newByteChannel())
        val callbacks = ArchiveCallbacks(file, password, cancelled, onProgress)
        try {
            val fileName = file.fileName?.toString()
            // An .exe is taken for an NSIS installer first: the PE reader would accept it and show only its resources.
            val handle = if (fileName?.endsWith(".exe", ignoreCase = true) == true) {
                try {
                    SevenZipNative.open(input, fileName, "Nsis", callbacks)
                } catch (e: SevenZipException) {
                    if (e.code != SevenZipNative.ERROR_NOT_ARCHIVE && e.code != SevenZipNative.ERROR_UNSUPPORTED) {
                        throw e
                    }
                    input.seek(0, 0)
                    SevenZipNative.open(input, fileName, null, callbacks)
                }
            } else {
                SevenZipNative.open(input, fileName, null, callbacks)
            }
            return OpenArchive(handle, input, callbacks)
        } catch (t: Throwable) {
            callbacks.close()
            input.close()
            throw t
        }
    }

    internal fun SevenZipException.toFileSystemException(file: Path): IOException =
        when (code) {
            SevenZipNative.ERROR_CANCELLED -> InterruptedIOException(message)
            SevenZipNative.ERROR_NEED_PASSWORD, SevenZipNative.ERROR_WRONG_PASSWORD ->
                ArchivePasswordRequiredException(file, message)
            else -> FileSystemException(file.toString(), null, message)
        }.apply { initCause(this@toFileSystemException) }

    /** A [SeekableByteChannel] as 7-Zip's input. */
    class ChannelInput(private val channel: SeekableByteChannel) : SevenZipInput, Closeable {
        private val size: Long by lazy { channel.size() }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) {
                return 0
            }
            val target = ByteBuffer.wrap(buffer, offset, length)
            while (true) {
                val count = channel.read(target)
                if (count != 0) {
                    return count
                }
            }
        }

        override fun seek(offset: Long, origin: Int): Long {
            val position = when (origin) {
                0 -> offset
                1 -> channel.position() + offset
                else -> size + offset
            }
            channel.position(position)
            return position
        }

        override fun size(): Long = size

        override fun close() {
            channel.close()
        }
    }

    /** Password, progress and the other volumes of a split archive. */
    class ArchiveCallbacks(
        private val file: Path,
        private val password: String?,
        private val cancelled: AtomicBoolean?,
        private val onProgress: ((Long, Long) -> Boolean)? = null
    ) : SevenZipCallbacks, Closeable {
        private val volumes = mutableListOf<ChannelInput>()

        override fun password(): String? = password

        override fun progress(completed: Long, total: Long): Boolean =
            cancelled?.get() != true && (onProgress?.invoke(completed, total) ?: true)

        override fun openVolume(name: String): SevenZipInput? {
            val sibling = file.resolveSibling(name)
            val input = try {
                ChannelInput(sibling.newByteChannel())
            } catch (e: IOException) {
                return null
            }
            synchronized(volumes) { volumes += input }
            return input
        }

        override fun close() {
            synchronized(volumes) {
                volumes.forEach {
                    try {
                        it.close()
                    } catch (_: IOException) {
                    }
                }
                volumes.clear()
            }
        }
    }

    /**
     * The data of one entry, extracted by a thread that hands it over in chunks, as 7-Zip pushes data. The first
     * chunk (or the first failure) is waited for in the constructor, so that a missing password shows at once.
     */
    private class EntryInputStream(
        private val file: Path,
        passwords: List<String>,
        private val entry: ReadArchive.Entry
    ) : InputStream() {
        private val queue = ArrayBlockingQueue<Any>(8)
        private val closed = AtomicBoolean()
        private val thread: Thread
        private var current: ByteArray? = null
        private var position = 0
        private var finished = false
        private var failure: IOException? = null
        private var first: Any? = null

        init {
            val newestFirst = passwords.asReversed().take(1)
            thread = Thread({ produce(newestFirst) }, "7z-extract").apply {
                isDaemon = true
                start()
            }
            // Wait until something happened, so that errors that are known early are thrown here.
            first = take()
            if (first is Throwable) {
                finish()
                throw asIOException(first as Throwable)
            }
        }

        private fun produce(passwords: List<String>) {
            try {
                open(file, passwords, closed).use { archive ->
                    var result = SevenZipNative.RESULT_OK
                    val sink = object : SevenZipExtractSink {
                        override fun openItem(index: Int): SevenZipOutput = object : SevenZipOutput {
                            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                                put(buffer.copyOfRange(offset, offset + length))
                            }
                        }

                        override fun closeItem(index: Int, result0: Int) {
                            result = result0
                        }
                    }
                    SevenZipNative.extract(archive.handle, intArrayOf(entry.sevenZipIndex), false, sink)
                    if (result != SevenZipNative.RESULT_OK) {
                        throw resultException(result)
                    }
                }
                put(END)
            } catch (t: Throwable) {
                if (!closed.get()) {
                    putQuietly(if (t is SevenZipException) t.toFileSystemException(file) else t)
                }
            }
        }

        private fun resultException(result: Int): IOException {
            val wrongPassword = entry.isEncrypted && (
                result == SevenZipNative.RESULT_WRONG_PASSWORD || result == SevenZipNative.RESULT_CRC_ERROR ||
                    result == SevenZipNative.RESULT_DATA_ERROR
                )
            val message = when (result) {
                SevenZipNative.RESULT_UNSUPPORTED_METHOD -> "Unsupported method"
                SevenZipNative.RESULT_CRC_ERROR -> "CRC error"
                SevenZipNative.RESULT_DATA_ERROR -> "Data error"
                SevenZipNative.RESULT_UNEXPECTED_END -> "Unexpected end of data"
                SevenZipNative.RESULT_WRONG_PASSWORD -> "Incorrect passphrase"
                else -> "Extraction error ($result)"
            }
            return if (wrongPassword) {
                ArchivePasswordRequiredException(file, "Incorrect passphrase")
            } else {
                FileSystemException(file.toString(), null, message)
            }
        }

        private fun put(item: Any) {
            while (!queue.offer(item, 100, TimeUnit.MILLISECONDS)) {
                if (closed.get()) {
                    throw InterruptedIOException("closed")
                }
            }
        }

        private fun putQuietly(item: Any) {
            try {
                put(item)
            } catch (_: InterruptedIOException) {
            }
        }

        private fun take(): Any {
            while (true) {
                queue.poll(100, TimeUnit.MILLISECONDS)?.let { return it }
                if (closed.get()) {
                    throw InterruptedIOException("closed")
                }
            }
        }

        private fun asIOException(t: Throwable): IOException =
            t as? IOException ?: IOException(t.message, t)

        private fun fill(): Boolean {
            if (finished) {
                failure?.let { throw it }
                return false
            }
            val item = first?.also { first = null } ?: take()
            when {
                item === END -> {
                    finished = true
                    return false
                }
                item is Throwable -> {
                    finished = true
                    failure = asIOException(item)
                    throw failure!!
                }
                else -> {
                    current = item as ByteArray
                    position = 0
                    return true
                }
            }
        }

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) == -1) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) {
                return 0
            }
            while (current == null || position >= current!!.size) {
                if (!fill()) {
                    return -1
                }
            }
            val chunk = current!!
            val count = minOf(len, chunk.size - position)
            System.arraycopy(chunk, position, b, off, count)
            position += count
            return count
        }

        override fun close() {
            finish()
        }

        private fun finish() {
            if (closed.compareAndSet(false, true)) {
                queue.clear()
                thread.join(3000)
            }
        }

        companion object {
            private val END = Any()
        }
    }
}
