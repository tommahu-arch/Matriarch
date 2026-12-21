/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.archiver

import java.io.IOException
import java.io.InputStream
import java8.nio.file.Path
import java8.nio.file.attribute.BasicFileAttributes
import me.zhanghai.android.files.provider.common.readAttributes
import me.zhanghai.android.files.provider.common.PosixFileMode
import me.zhanghai.android.files.provider.common.PosixFileType
import me.zhanghai.android.files.provider.common.newInputStream
import org.brotli.dec.BrotliInputStream

/** A `.br` file is one Brotli-compressed file, which libarchive cannot read; it shows as an archive with one entry. */
object BrotliArchiveReader {
    fun handles(file: Path): Boolean = file.fileName?.toString()?.endsWith(".br", ignoreCase = true) == true

    fun readEntries(file: Path): List<ReadArchive.Entry> {
        val name = file.fileName.toString().dropLast(3).ifEmpty { "data" }
        val attributes = try {
            file.readAttributes(BasicFileAttributes::class.java)
        } catch (e: IOException) {
            null
        }
        return listOf(
            ReadArchive.Entry(
                name, false, attributes?.lastModifiedTime(), null, null, PosixFileType.REGULAR_FILE,
                // The size is not stored in the file.
                0, null, null, PosixFileMode.FILE_DEFAULT, null
            )
        )
    }

    @Throws(IOException::class)
    fun newInputStream(file: Path): InputStream {
        val input = file.newInputStream()
        try {
            return BrotliInputStream(input)
        } catch (t: Throwable) {
            input.close()
            throw t
        }
    }
}
