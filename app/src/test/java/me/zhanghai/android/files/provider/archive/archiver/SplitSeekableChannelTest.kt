/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.archiver

import java.nio.ByteBuffer
import java.util.Random
import java8.nio.channels.SeekableByteChannel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitSeekableChannelTest {
    /** A file kept in memory. */
    private class MemoryChannel(val data: java.io.ByteArrayOutputStream = java.io.ByteArrayOutputStream()) :
        SeekableByteChannel {
        var bytes = ByteArray(0)
        private var position = 0L
        var closed = false

        override fun isOpen() = !closed
        override fun close() { closed = true }
        override fun position() = position
        override fun position(newPosition: Long): SeekableByteChannel { position = newPosition; return this }
        override fun size() = bytes.size.toLong()
        override fun read(dst: ByteBuffer): Int {
            if (position >= bytes.size) return -1
            val n = minOf(dst.remaining(), (bytes.size - position).toInt())
            dst.put(bytes, position.toInt(), n)
            position += n
            return n
        }
        override fun write(src: ByteBuffer): Int {
            val n = src.remaining()
            val end = (position + n).toInt()
            if (end > bytes.size) bytes = bytes.copyOf(end)
            src.get(bytes, position.toInt(), n)
            position += n
            return n
        }
        override fun truncate(size: Long): SeekableByteChannel {
            if (size < bytes.size) bytes = bytes.copyOf(size.toInt())
            return this
        }
    }

    private class MemoryStore : VolumeStore {
        val files = sortedMapOf<Int, MemoryChannel>()
        var opened = 0

        override fun open(index: Int, create: Boolean): SeekableByteChannel {
            ++opened
            val existing = files[index]
            if (existing != null) {
                // A closed volume is opened again with its content, as a file would be.
                return MemoryChannel().also { it.bytes = existing.bytes; files[index] = it }
            }
            check(create) { "volume $index does not exist" }
            return MemoryChannel().also { files[index] = it }
        }

        override fun delete(index: Int) {
            files.remove(index)
        }

        fun joined(): ByteArray = files.values.fold(ByteArray(0)) { acc, f -> acc + f.bytes }
    }

    @Test
    fun sequentialWriteIsCutIntoVolumes() {
        val store = MemoryStore()
        val channel = SplitSeekableChannel(100, store)
        val data = ByteArray(250) { it.toByte() }
        assertEquals(250, channel.write(ByteBuffer.wrap(data)))
        channel.close()
        assertEquals(3, store.files.size)
        assertEquals(100, store.files.getValue(0).bytes.size)
        assertEquals(100, store.files.getValue(1).bytes.size)
        assertEquals(50, store.files.getValue(2).bytes.size)
        assertArrayEquals(data, store.joined())
        assertEquals(250, channel.size())
        assertEquals(3, channel.volumeCount)
    }

    @Test
    fun writesThatCrossVolumeBoundariesKeepTheirBytes() {
        val store = MemoryStore()
        val channel = SplitSeekableChannel(64, store)
        val data = ByteArray(1000).also { Random(1).nextBytes(it) }
        var offset = 0
        val random = Random(2)
        while (offset < data.size) {
            val n = minOf(1 + random.nextInt(150), data.size - offset)
            channel.write(data, offset, n)
            offset += n
        }
        channel.close()
        assertArrayEquals(data, store.joined())
        assertTrue(store.files.values.toList().dropLast(1).all { it.bytes.size == 64 })
    }

    @Test
    fun seekingBackToWriteHeadersChangesTheRightVolume() {
        val store = MemoryStore()
        val channel = SplitSeekableChannel(100, store)
        val data = ByteArray(350) { 1 }
        channel.write(data, 0, data.size)
        // A header at the start and a value in the middle of the second volume.
        channel.seek(0, 0)
        channel.write(byteArrayOf(9, 9, 9), 0, 3)
        channel.seek(150, 0)
        channel.write(byteArrayOf(7), 0, 1)
        // Appending after seeking back to the end.
        assertEquals(350, channel.seek(0, 2))
        channel.write(byteArrayOf(5, 5), 0, 2)
        channel.close()
        val expected = data.copyOf(352).also {
            it[0] = 9; it[1] = 9; it[2] = 9; it[150] = 7; it[350] = 5; it[351] = 5
        }
        assertArrayEquals(expected, store.joined())
        assertEquals(4, store.files.size)
    }

    @Test
    fun staysWithinAFewOpenVolumes() {
        val store = MemoryStore()
        val channel = SplitSeekableChannel(10, store)
        channel.write(ByteArray(200), 0, 200)
        val closed = store.files.values.count { it.closed }
        assertTrue("closed $closed", closed >= 20 - 5)
        channel.close()
        assertTrue(store.files.values.all { it.closed })
    }

    @Test
    fun truncateRemovesVolumesAndShortensTheLast() {
        val store = MemoryStore()
        val channel = SplitSeekableChannel(100, store)
        channel.write(ByteArray(350) { it.toByte() }, 0, 350)
        channel.setSize(120)
        assertEquals(120, channel.size())
        assertEquals(setOf(0, 1), store.files.keys)
        assertEquals(20, store.files.getValue(1).bytes.size)
        channel.close()
        assertEquals(120, store.joined().size)
    }

    @Test
    fun readsWhatWasWritten() {
        val store = MemoryStore()
        val channel = SplitSeekableChannel(64, store)
        val data = ByteArray(300).also { Random(3).nextBytes(it) }
        channel.write(data, 0, data.size)
        channel.position(0)
        val out = ByteBuffer.allocate(300)
        var total = 0
        while (true) {
            val n = channel.read(out)
            if (n < 0) break
            total += n
        }
        assertEquals(300, total)
        assertArrayEquals(data, out.array())
        assertEquals(-1, channel.read(ByteBuffer.allocate(1)))
    }

    @Test
    fun optionsSurviveSerialization() {
        val options = ArchiveCreateOptions(
            format = ArchiveFormat.SEVEN_Z, level = 9, method = "PPMd", solid = false, password = "secret",
            encryption = ZipEncryption.ZIP_CRYPTO, encryptNames = true, volumeSize = 4_294_967_295, verify = false
        )
        val text = options.serialize()
        assertFalse(text.contains("secret"))
        assertEquals(options.copy(password = null), ArchiveCreateOptions.parse(text))
        // Garbage and old values fall back to defaults.
        assertEquals(ArchiveCreateOptions(), ArchiveCreateOptions.parse("format=NOPE\nlevel=x\nmethod=\n"))
        assertEquals(ArchiveCreateOptions(), ArchiveCreateOptions.parse(null))
        // A method of another format is dropped.
        assertEquals("", ArchiveCreateOptions.parse("format=ZIP\nmethod=LZMA2").method)
    }

    @Test
    fun sevenZipPropertiesFollowTheOptions() {
        val sevenZ = ArchiveCreateOptions(
            format = ArchiveFormat.SEVEN_Z, level = 7, method = "LZMA", solid = false, password = "p",
            encryptNames = true
        )
        assertEquals(
            mapOf("x" to "7", "m" to "LZMA", "s" to "off", "he" to "on"), sevenZ.sevenZipProperties()
        )
        // No password: nothing about encryption. Store: no method, no solid.
        assertEquals(
            mapOf("x" to "0"),
            sevenZ.copy(level = 0, password = null).sevenZipProperties()
        )
        val zip = ArchiveCreateOptions(
            format = ArchiveFormat.ZIP, level = 9, password = "p", encryption = ZipEncryption.AES128,
            encryptNames = true, solid = false
        )
        assertEquals(mapOf("x" to "9", "em" to "AES128"), zip.sevenZipProperties())
        assertEquals(1, ArchiveCreateOptions(format = ArchiveFormat.TAR_ZST, level = 1).filterLevel())
        assertEquals(19, ArchiveCreateOptions(format = ArchiveFormat.TAR_ZST, level = 9).filterLevel())
        assertEquals(6, ArchiveCreateOptions(format = ArchiveFormat.TAR_GZ, level = 6).filterLevel())
    }
}
