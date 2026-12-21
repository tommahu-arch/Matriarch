/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.sevenzip

import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Creates archives with the 7-Zip bridge and checks them with the desktop 7-Zip (`7z` in PATH, tests are skipped
 * without it) and by reading them back. Needs the host libraries like [SevenZipNativeTest].
 */
class SevenZipCreateTest {
    companion object {
        private var available = false
        private val sevenZip: String? = listOf("7zz", "7z").firstNotNullOfOrNull { name ->
            System.getenv("PATH").orEmpty().split(':').map { File(it, name) }.firstOrNull { it.canExecute() }?.path
        }

        @BeforeClass
        @JvmStatic
        fun loadLibraries() {
            val directory = System.getenv("MATRIARCH_SEVENZIP_DIR")?.let { File(it) }
                ?: generateSequence(File("").absoluteFile) { it.parentFile }
                    .map { File(it, "sevenzip/build/host") }
                    .firstOrNull { it.isDirectory }
            if (directory != null && File(directory, "libsevenzipjni.so").isFile) {
                System.setProperty(SevenZipNative.LIBRARY_DIRECTORY_PROPERTY, directory.path)
                available = true
            }
        }
    }

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private class Entry(val path: String, val data: ByteArray?, val time: Long = 0, val attributes: Int = 0)

    private class ListSource(private val entries: List<Entry>) : SevenZipUpdateSource {
        val results = mutableMapOf<Int, Int>()

        override fun itemCount() = entries.size

        override fun path(index: Int) = entries[index].path

        override fun isDirectory(index: Int) = entries[index].data == null

        override fun size(index: Int) = entries[index].data?.size?.toLong() ?: 0

        override fun modifiedTime(index: Int) = entries[index].time

        override fun attributes(index: Int) = entries[index].attributes

        override fun openItem(index: Int): SevenZipInput {
            val data = entries[index].data!!
            var position = 0
            return object : SevenZipInput {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    if (position >= data.size) return -1
                    val n = minOf(length, data.size - position)
                    System.arraycopy(data, position, buffer, offset, n)
                    position += n
                    return n
                }

                override fun seek(offset: Long, origin: Int): Long {
                    position = when (origin) {
                        0 -> offset
                        1 -> position + offset
                        else -> data.size + offset
                    }.toInt()
                    return position.toLong()
                }

                override fun size() = data.size.toLong()
            }
        }

        override fun closeItem(index: Int, result: Int) {
            results[index] = result
        }
    }

    private class FileOutput(file: File) : SevenZipSeekableOutput, AutoCloseable {
        private val raf = RandomAccessFile(file, "rw")

        override fun write(buffer: ByteArray, offset: Int, length: Int) = raf.write(buffer, offset, length)

        override fun seek(offset: Long, origin: Int): Long {
            val target = when (origin) {
                0 -> offset
                1 -> raf.filePointer + offset
                else -> raf.length() + offset
            }
            raf.seek(target)
            return target
        }

        override fun setSize(size: Long) = raf.setLength(size)

        override fun close() = raf.close()
    }

    private class Callbacks(var progressCalls: Int = 0, val cancel: Boolean = false) : SevenZipCallbacks {
        override fun password(): String? = null
        override fun progress(completed: Long, total: Long): Boolean {
            ++progressCalls
            return !cancel
        }
        override fun openVolume(name: String): SevenZipInput? = null
    }

    private val text = "The quick brown fox jumps over the lazy dog.\n".repeat(2000).toByteArray()
    private val random = ByteArray(30000).also { java.util.Random(7).nextBytes(it) }
    private val entries = listOf(
        Entry("docs", null, attributes = 0x10),
        Entry("docs/fox.txt", text, time = 133_000_000_000_000_000L, attributes = 0x20),
        Entry("docs/ünï côdé.txt", "unicode\n".toByteArray()),
        Entry("random.bin", random),
        Entry("empty.txt", ByteArray(0))
    )

    private fun create(
        format: String,
        name: String,
        options: Map<String, String> = emptyMap(),
        password: String? = null,
        callbacks: Callbacks = Callbacks()
    ): File {
        assumeTrue("host libraries not built (sevenzip/build-host.sh)", available)
        val file = File(temporaryFolder.root, name)
        FileOutput(file).use { out ->
            SevenZipNative.create(
                format, out, ListSource(entries), options.keys.toTypedArray(), options.values.toTypedArray(),
                password, callbacks
            )
        }
        return file
    }

    private fun run7z(vararg args: String): Pair<Int, String> {
        assumeTrue("7z not in PATH", sevenZip != null)
        val process = ProcessBuilder(listOf(sevenZip!!) + args).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertTrue(process.waitFor(60, TimeUnit.SECONDS))
        return process.exitValue() to output
    }

    private fun assertExtractsLikeEntries(archive: File, vararg extra: String) {
        val target = temporaryFolder.newFolder()
        val (code, output) = run7z("x", "-y", "-o${target.path}", archive.path, *extra)
        assertEquals(output, 0, code)
        assertArrayEquals(text, File(target, "docs/fox.txt").readBytes())
        assertEquals("unicode\n", File(target, "docs/ünï côdé.txt").readText())
        assertArrayEquals(random, File(target, "random.bin").readBytes())
        assertEquals(0L, File(target, "empty.txt").length())
        assertTrue(File(target, "docs").isDirectory)
    }

    @Test
    fun creates7z() {
        val callbacks = Callbacks()
        val archive = create("7z", "a.7z", callbacks = callbacks)
        assertTrue(callbacks.progressCalls > 0)
        assertExtractsLikeEntries(archive)
        val (code, output) = run7z("t", archive.path)
        assertEquals(output, 0, code)
    }

    @Test
    fun levelChangesSize() {
        val store = create("7z", "store.7z", mapOf("x" to "0"))
        val ultra = create("7z", "ultra.7z", mapOf("x" to "9"))
        assertTrue("${store.length()} vs ${ultra.length()}", store.length() > ultra.length() + 50_000)
    }

    @Test
    fun methodOption() {
        val archive = create("7z", "ppmd.7z", mapOf("m" to "PPMd"))
        val (code, output) = run7z("l", "-slt", archive.path)
        assertEquals(output, 0, code)
        assertTrue(output, output.contains("PPMD"))
    }

    @Test
    fun encrypted7zWithHiddenNames() {
        val archive = create("7z", "enc.7z", mapOf("he" to "on"), password = "pässword")
        // Without the password even the names are unreadable.
        val (listCode, listOutput) = run7z("l", "-p", archive.path)
        assertTrue(listOutput, listCode != 0 || !listOutput.contains("fox.txt"))
        assertExtractsLikeEntries(archive, "-ppässword")
        val (wrongCode, _) = run7z("t", "-pwrong", archive.path)
        assertTrue(wrongCode != 0)
    }

    @Test
    fun encrypted7zKeepsNamesVisibleByDefault() {
        val archive = create("7z", "enc2.7z", password = "secret")
        val (code, output) = run7z("l", archive.path)
        assertEquals(output, 0, code)
        assertTrue(output, output.contains("fox.txt"))
        assertExtractsLikeEntries(archive, "-psecret")
    }

    @Test
    fun zipWithAes256() {
        val archive = create("zip", "aes.zip", mapOf("em" to "AES256"), password = "secret")
        val (code, output) = run7z("l", "-slt", archive.path)
        assertEquals(output, 0, code)
        assertTrue(output, output.contains("AES-256"))
        assertExtractsLikeEntries(archive, "-psecret")
    }

    @Test
    fun zipWithLegacyEncryption() {
        val archive = create("zip", "legacy.zip", mapOf("em" to "ZipCrypto"), password = "secret")
        val (code, output) = run7z("l", "-slt", archive.path)
        assertEquals(output, 0, code)
        assertTrue(output, output.contains("ZipCrypto"))
        assertExtractsLikeEntries(archive, "-psecret")
    }

    @Test
    fun createsWim() {
        val archive = create("wim", "a.wim")
        val (code, output) = run7z("l", archive.path)
        assertEquals(output, 0, code)
        assertTrue(output, output.contains("fox.txt"))
    }

    @Test
    fun readsBackWhatItCreated() {
        val archive = create("7z", "roundtrip.7z", password = "secret", options = mapOf("he" to "on"))
        val callbacks = object : SevenZipCallbacks {
            override fun password() = "secret"
            override fun progress(completed: Long, total: Long) = true
            override fun openVolume(name: String): SevenZipInput? = null
        }
        val raf = RandomAccessFile(archive, "r")
        val input = object : SevenZipInput {
            override fun read(buffer: ByteArray, offset: Int, length: Int) = raf.read(buffer, offset, length)
            override fun seek(offset: Long, origin: Int): Long {
                val target = when (origin) { 0 -> offset; 1 -> raf.filePointer + offset; else -> raf.length() + offset }
                raf.seek(target)
                return target
            }
            override fun size() = raf.length()
        }
        val handle = SevenZipNative.open(input, archive.name, null, callbacks)
        try {
            val names = (0 until SevenZipNative.itemCount(handle)).map {
                SevenZipNative.itemString(handle, it, SevenZipNative.PROP_PATH)
            }
            assertEquals(entries.map { it.path }.toSet(), names.toSet())
        } finally {
            SevenZipNative.close(handle)
            raf.close()
        }
    }

    @Test
    fun cancelStopsCreation() {
        try {
            create("7z", "cancel.7z", callbacks = Callbacks(cancel = true))
            fail("expected cancellation")
        } catch (e: SevenZipException) {
            assertEquals(SevenZipNative.ERROR_CANCELLED, e.code)
        }
    }

    @Test
    fun rejectsFormatsThatCannotBeCreated() {
        try {
            create("SquashFS", "x.sqfs")
            fail("expected an error")
        } catch (e: SevenZipException) {
            assertEquals(SevenZipNative.ERROR_UNSUPPORTED, e.code)
        }
    }
}
