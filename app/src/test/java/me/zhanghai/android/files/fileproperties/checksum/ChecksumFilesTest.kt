package me.zhanghai.android.files.fileproperties.checksum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChecksumFilesTest {
    private val sha256 = "a".repeat(64)

    @Test
    fun algorithmOfUsesExtension() {
        assertEquals(ChecksumInfo.Algorithm.SHA256, ChecksumFiles.algorithmOf("x.iso.SHA256"))
        assertEquals(ChecksumInfo.Algorithm.CRC32, ChecksumFiles.algorithmOf("x.sfv"))
        assertNull(ChecksumFiles.algorithmOf("sha256"))
        assertNull(ChecksumFiles.algorithmOf("x.txt"))
    }

    @Test
    fun withExtensionReplacesOrAppends() {
        assertEquals("a.md5", ChecksumFiles.withExtension("a.sha256", ChecksumInfo.Algorithm.MD5))
        assertEquals("a.iso.md5", ChecksumFiles.withExtension("a.iso", ChecksumInfo.Algorithm.MD5))
    }

    @Test
    fun roundTripsIncludingEscapedNames() {
        val names = listOf("dir/a b.txt", "we\\ird\nname")
        val text = names.joinToString("") { ChecksumFiles.formatLine(sha256.uppercase(), it) }
        val parsed = ChecksumFiles.parse(text, ChecksumInfo.Algorithm.SHA256)
        assertEquals(names, parsed.entries.map { it.path })
        assertEquals(sha256, parsed.entries[0].hash)
        assertEquals(0, parsed.malformedLineCount)
    }

    @Test
    fun parsesBinaryModeCommentsAndMalformedLines() {
        val text = "# comment\n$sha256 *bin.dat\r\n\nnot a line\n${"b".repeat(63)}  short\n"
        val parsed = ChecksumFiles.parse(text, ChecksumInfo.Algorithm.SHA256)
        assertEquals(listOf("bin.dat"), parsed.entries.map { it.path })
        assertEquals(2, parsed.malformedLineCount)
    }

    @Test
    fun parsesSfv() {
        val parsed = ChecksumFiles.parse("; hi\nfile one.bin DEADBEEF\n", ChecksumInfo.Algorithm.CRC32)
        assertEquals("file one.bin", parsed.entries.single().path)
        assertEquals("deadbeef", parsed.entries.single().hash)
    }
}
