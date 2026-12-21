/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.sevenzip

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test

/**
 * Runs the 7-Zip bridge on this computer. Needs `sevenzip/build-host.sh` to have been run (the libraries are looked
 * for in `MATRIARCH_SEVENZIP_DIR` or `sevenzip/build/host`); the tests are skipped otherwise.
 */
class SevenZipNativeTest {
    companion object {
        private var available = false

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

        private fun fixture(name: String): File =
            File(SevenZipNativeTest::class.java.getResource("/sevenzip/$name")!!.toURI())
    }

    private class FileInput(private val file: File) : SevenZipInput, AutoCloseable {
        private val raf = RandomAccessFile(file, "r")

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = raf.read(buffer, offset, length)

        override fun seek(offset: Long, origin: Int): Long {
            val target = when (origin) {
                0 -> offset
                1 -> raf.filePointer + offset
                else -> raf.length() + offset
            }
            raf.seek(target)
            return target
        }

        override fun size(): Long = raf.length()

        override fun close() = raf.close()
    }

    private class Callbacks(
        private val password: String? = null,
        private val directory: File? = null
    ) : SevenZipCallbacks {
        var passwordAsked = 0
        var lastCompleted = 0L
        val volumes = mutableListOf<String>()

        override fun password(): String? {
            ++passwordAsked
            return password
        }

        override fun progress(completed: Long, total: Long): Boolean {
            lastCompleted = completed
            return true
        }

        override fun openVolume(name: String): SevenZipInput? {
            volumes += name
            val file = File(directory ?: return null, name)
            return if (file.isFile) FileInput(file) else null
        }
    }

    private class CollectingSink : SevenZipExtractSink {
        val data = mutableMapOf<Int, ByteArrayOutputStream>()
        val results = mutableMapOf<Int, Int>()

        override fun openItem(index: Int): SevenZipOutput {
            val out = ByteArrayOutputStream().also { data[index] = it }
            return object : SevenZipOutput {
                override fun write(buffer: ByteArray, offset: Int, length: Int) = out.write(buffer, offset, length)
            }
        }

        override fun closeItem(index: Int, result: Int) {
            results[index] = result
        }
    }

    private fun <T> withArchive(
        name: String,
        callbacks: SevenZipCallbacks = Callbacks(),
        format: String? = null,
        block: (Long) -> T
    ): T {
        assumeTrue("host libraries not built (sevenzip/build-host.sh)", available)
        val file = fixture(name)
        FileInput(file).use { input ->
            val handle = SevenZipNative.open(input, file.name, format, callbacks)
            try {
                return block(handle)
            } finally {
                SevenZipNative.close(handle)
            }
        }
    }

    private fun paths(handle: Long): Map<String, Int> =
        (0 until SevenZipNative.itemCount(handle)).associateBy { SevenZipNative.itemString(handle, it, SevenZipNative.PROP_PATH)!! }

    private fun extractAll(handle: Long): CollectingSink =
        CollectingSink().also { SevenZipNative.extract(handle, null, false, it) }

    private val expectedPaths = setOf("hello.txt", "dir", "dir/numbers.txt", "dir/empty.txt", "dir/ünï.txt", "dir/random.bin")

    @Test
    fun readsSplitZipByNumberedVolumes() {
        assumeTrue(available)
        val callbacks = Callbacks(directory = fixture("multi.zip.001").parentFile)
        withArchive("multi.zip.001", callbacks) { handle ->
            val items = paths(handle)
            assertEquals(expectedPaths, items.keys)
            val sink = extractAll(handle)
            assertArrayEquals(
                fixture("random.bin.expected").readBytes(),
                sink.data.getValue(items.getValue("dir/random.bin")).toByteArray()
            )
        }
        assertTrue(callbacks.volumes.isNotEmpty())
    }

    @Test
    fun readsInfoZipSplitArchive() {
        assumeTrue(available)
        val callbacks = Callbacks(directory = fixture("splitz.zip").parentFile)
        withArchive("splitz.zip", callbacks) { handle ->
            val items = paths(handle)
            assertEquals(expectedPaths, items.keys)
            val sink = extractAll(handle)
            assertArrayEquals(
                fixture("random.bin.expected").readBytes(),
                sink.data.getValue(items.getValue("dir/random.bin")).toByteArray()
            )
        }
        assertTrue("volumes asked for: ${callbacks.volumes}", callbacks.volumes.isNotEmpty())
    }

    @Test
    fun readsIsoImage() {
        assumeTrue(available)
        withArchive("disc.iso", Callbacks()) { handle ->
            assertTrue(paths(handle).keys.containsAll(setOf("hello.txt", "dir/numbers.txt")))
            val items = paths(handle)
            val sink = extractAll(handle)
            assertEquals("Hello, 7-Zip!\n", String(sink.data.getValue(items.getValue("hello.txt")).toByteArray()))
        }
    }

    @Test
    fun brotliFilesDecode() {
        val expected = (1..3000).joinToString("\n", postfix = "\n")
        org.brotli.dec.BrotliInputStream(java.io.FileInputStream(fixture("numbers.txt.br"))).use {
            assertEquals(expected, String(it.readBytes()))
        }
    }

    @Test
    fun listsFormats() {
        assumeTrue(available)
        val names = SevenZipNative.formats().map { it.substringBefore('|') }
        for (name in listOf("7z", "Wim", "SquashFS", "Cramfs", "Arj", "Chm", "Nsis", "Xar")) {
            assertTrue("$name missing in $names", names.any { it.equals(name, ignoreCase = true) })
        }
        assertTrue("RAR must not be built in: $names", names.none { it.startsWith("Rar", ignoreCase = true) })
        val sevenZ = SevenZipNative.formats().first { it.startsWith("7z|") }
        assertTrue(sevenZ.endsWith("|1"))
    }

    @Test
    fun readsPlainArchive() = withArchive("plain.7z") { handle ->
        assertEquals("7z", SevenZipNative.formatName(handle))
        val items = paths(handle)
        assertEquals(expectedPaths, items.keys)
        val hello = items.getValue("hello.txt")
        assertEquals(14L, SevenZipNative.itemLong(handle, hello, SevenZipNative.PROP_SIZE))
        assertEquals(0L, SevenZipNative.itemLong(handle, hello, SevenZipNative.PROP_IS_DIR))
        assertEquals(1L, SevenZipNative.itemLong(handle, items.getValue("dir"), SevenZipNative.PROP_IS_DIR))
        assertTrue(SevenZipNative.itemLong(handle, hello, SevenZipNative.PROP_MODIFICATION_TIME) > 0)
        val sink = extractAll(handle)
        assertEquals("Hello, 7-Zip!\n", sink.data.getValue(hello).toString("UTF-8"))
        assertArrayEquals(
            fixture("random.bin.expected").readBytes(), sink.data.getValue(items.getValue("dir/random.bin")).toByteArray()
        )
        assertEquals(0, sink.results.getValue(hello))
        assertTrue(sink.data.getValue(items.getValue("dir/empty.txt")).size() == 0)
    }

    @Test
    fun extractsSelectedItemOnly() = withArchive("plain.7z") { handle ->
        val items = paths(handle)
        val sink = CollectingSink()
        SevenZipNative.extract(handle, intArrayOf(items.getValue("hello.txt")), false, sink)
        assertEquals(setOf(items.getValue("hello.txt")), sink.data.keys)
    }

    @Test
    fun skipsItemsTheSinkRefuses() = withArchive("plain.7z") { handle ->
        val items = paths(handle)
        val wanted = items.getValue("hello.txt")
        val sink = object : SevenZipExtractSink {
            val seen = mutableSetOf<Int>()
            override fun openItem(index: Int): SevenZipOutput? = if (index == wanted) object : SevenZipOutput {
                override fun write(buffer: ByteArray, offset: Int, length: Int) { seen += index }
            } else null
            override fun closeItem(index: Int, result: Int) {}
        }
        SevenZipNative.extract(handle, null, false, sink)
        assertEquals(setOf(wanted), sink.seen)
    }

    @Test
    fun encryptedDataNeedsPassword() {
        val callbacks = Callbacks(password = null)
        withArchive("encrypted.7z", callbacks) { handle ->
            // The file names are readable, the data is not.
            assertEquals(expectedPaths, paths(handle).keys)
            try {
                SevenZipNative.extract(handle, null, false, CollectingSink())
                fail("expected a password request")
            } catch (e: SevenZipException) {
                assertEquals(SevenZipNative.ERROR_NEED_PASSWORD, e.code)
            }
        }
    }

    @Test
    fun encryptedDataWithPassword() {
        withArchive("encrypted.7z", Callbacks(password = "secret")) { handle ->
            val items = paths(handle)
            val sink = extractAll(handle)
            assertEquals("Hello, 7-Zip!\n", sink.data.getValue(items.getValue("hello.txt")).toString("UTF-8"))
        }
    }

    @Test
    fun wrongPasswordIsDetected() {
        withArchive("encrypted.7z", Callbacks(password = "nope")) { handle ->
            val items = paths(handle)
            val sink = CollectingSink()
            try {
                SevenZipNative.extract(handle, null, false, sink)
            } catch (_: SevenZipException) {
            }
            val result = sink.results.getValue(items.getValue("hello.txt"))
            assertTrue("result $result", result != SevenZipNative.RESULT_OK)
        }
    }

    @Test
    fun headerEncryptedNeedsPasswordToOpen() {
        assumeTrue(available)
        val callbacks = Callbacks(password = null)
        try {
            withArchive("header-encrypted.7z", callbacks) { }
            fail("expected a password request")
        } catch (e: SevenZipException) {
            assertEquals(SevenZipNative.ERROR_NEED_PASSWORD, e.code)
        }
        assertTrue(callbacks.passwordAsked > 0)
    }

    @Test
    fun headerEncryptedWrongPassword() {
        assumeTrue(available)
        try {
            withArchive("header-encrypted.7z", Callbacks(password = "wrong")) { }
            fail("expected an error")
        } catch (e: SevenZipException) {
            assertEquals(SevenZipNative.ERROR_WRONG_PASSWORD, e.code)
        }
    }

    @Test
    fun headerEncryptedWithPassword() {
        withArchive("header-encrypted.7z", Callbacks(password = "secret")) { handle ->
            assertEquals(expectedPaths, paths(handle).keys)
            val items = paths(handle)
            val sink = extractAll(handle)
            assertEquals("Hello, 7-Zip!\n", sink.data.getValue(items.getValue("hello.txt")).toString("UTF-8"))
        }
    }

    @Test
    fun readsMultiVolumeArchive() {
        val directory = fixture("multi.7z.001").parentFile
        val callbacks = Callbacks(directory = directory)
        withArchive("multi.7z.001", callbacks) { handle ->
            val items = paths(handle)
            assertEquals(expectedPaths, items.keys)
            val sink = extractAll(handle)
            assertArrayEquals(
                fixture("random.bin.expected").readBytes(),
                sink.data.getValue(items.getValue("dir/random.bin")).toByteArray()
            )
        }
        assertTrue("volumes asked for: ${callbacks.volumes}", callbacks.volumes.isNotEmpty())
    }

    @Test
    fun readsWim() = withArchive("image.wim") { handle ->
        assertEquals("wim", SevenZipNative.formatName(handle).lowercase())
        val names = paths(handle).keys
        assertTrue(names.toString(), names.any { it.endsWith("hello.txt") })
    }

    @Test
    fun rejectsNonArchive() {
        assumeTrue(available)
        try {
            withArchive("random.bin.expected") { }
            fail("expected an error")
        } catch (e: SevenZipException) {
            assertEquals(SevenZipNative.ERROR_NOT_ARCHIVE, e.code)
        }
    }

    @Test
    fun callbackExceptionsComeBack() {
        assumeTrue(available)
        val file = fixture("plain.7z")
        val failing = object : SevenZipInput {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = throw java.io.IOException("boom")
            override fun seek(offset: Long, origin: Int): Long = 0
            override fun size(): Long = file.length()
        }
        try {
            SevenZipNative.open(failing, file.name, null, Callbacks())
            fail("expected the exception")
        } catch (e: java.io.IOException) {
            assertEquals("boom", e.message)
        }
    }

    @Test
    fun cancelStopsExtraction() = withArchive("plain.7z", object : SevenZipCallbacks {
        override fun password(): String? = null
        override fun progress(completed: Long, total: Long): Boolean = false
        override fun openVolume(name: String): SevenZipInput? = null
    }) { handle ->
        try {
            SevenZipNative.extract(handle, null, false, CollectingSink())
            fail("expected cancellation")
        } catch (e: SevenZipException) {
            assertEquals(SevenZipNative.ERROR_CANCELLED, e.code)
        }
    }

    @Test
    fun archivePropertiesAreAvailable() = withArchive("plain.7z") { handle ->
        assertNotNull(SevenZipNative.archiveLong(handle, SevenZipNative.PROP_PHYSICAL_SIZE))
        assertTrue(SevenZipNative.archiveLong(handle, SevenZipNative.PROP_PHYSICAL_SIZE) > 0)
    }
}
