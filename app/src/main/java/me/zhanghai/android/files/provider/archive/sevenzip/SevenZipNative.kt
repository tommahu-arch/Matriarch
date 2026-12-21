/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.sevenzip

import java.io.IOException

/**
 * Failure reported by the 7-Zip bridge. [code] is one of the `ERROR_` constants of [SevenZipNative].
 */
class SevenZipException(message: String, val code: Int) : IOException(message)

/** A seekable byte source the native side reads an archive (or one volume of it) from. */
interface SevenZipInput {
    /** Reads up to [length] bytes into [buffer] at [offset]; returns the count, or -1 at the end. */
    fun read(buffer: ByteArray, offset: Int, length: Int): Int

    /** [origin] is 0 (from start), 1 (from current) or 2 (from end). Returns the new position. */
    fun seek(offset: Long, origin: Int): Long

    fun size(): Long
}

/** Where the native side writes extracted data. */
interface SevenZipOutput {
    fun write(buffer: ByteArray, offset: Int, length: Int)
}

/** The archive being created: random access, as 7-Zip goes back to write headers. */
interface SevenZipSeekableOutput : SevenZipOutput {
    /** [origin] is 0 (from start), 1 (from current) or 2 (from end). Returns the new position. */
    fun seek(offset: Long, origin: Int): Long

    fun setSize(size: Long)
}

/** The items of an archive being created. Paths use `/` and are relative; sizes and times are those of the data. */
interface SevenZipUpdateSource {
    fun itemCount(): Int

    fun path(index: Int): String

    fun isDirectory(index: Int): Boolean

    fun size(index: Int): Long

    /** 100 ns ticks since 1601, or 0 when unknown. */
    fun modifiedTime(index: Int): Long

    /** Windows attribute bits, plus the Unix mode shifted left by 16 with 0x8000 set. */
    fun attributes(index: Int): Int

    /** The data of a file; it must be seekable (some formats read it twice). Null leaves the item out. */
    fun openItem(index: Int): SevenZipInput?

    /** Called when 7-Zip is done with the item; [result] is 0 on success. */
    fun closeItem(index: Int, result: Int)
}

interface SevenZipCallbacks {
    /** The password, or null if the user has none or cancelled. */
    fun password(): String?

    /** Returns false to cancel the operation. */
    fun progress(completed: Long, total: Long): Boolean

    /** The input for another volume of a multi-volume archive, or null if there is none. */
    fun openVolume(name: String): SevenZipInput?
}

interface SevenZipExtractSink {
    /** The output for the item, or null to skip it. */
    fun openItem(index: Int): SevenZipOutput?

    /** Called when the item is done; [result] is 0 for success, else one of the `RESULT_` constants. */
    fun closeItem(index: Int, result: Int)
}

/**
 * Native entry points of the 7-Zip bridge (`libsevenzipjni.so`, built by `sevenzip/build.sh`). A handle is the
 * address of an open archive; it must be closed. Calls on one handle must not overlap.
 */
object SevenZipNative {
    const val ERROR_NEED_PASSWORD = 1
    const val ERROR_NOT_ARCHIVE = 2
    const val ERROR_UNSUPPORTED = 3
    const val ERROR_DATA = 4
    const val ERROR_CANCELLED = 5
    const val ERROR_IO = 6
    const val ERROR_WRONG_PASSWORD = 7

    // NExtract::NOperationResult of 7-Zip.
    const val RESULT_OK = 0
    const val RESULT_UNSUPPORTED_METHOD = 1
    const val RESULT_DATA_ERROR = 2
    const val RESULT_CRC_ERROR = 3
    const val RESULT_UNAVAILABLE = 4
    const val RESULT_UNEXPECTED_END = 5
    const val RESULT_DATA_AFTER_END = 6
    const val RESULT_IS_NOT_ARCHIVE = 7
    const val RESULT_HEADERS_ERROR = 8
    const val RESULT_WRONG_PASSWORD = 9

    // PROPID values of 7-Zip (PropID.h).
    const val PROP_PATH = 3
    const val PROP_IS_DIR = 6
    const val PROP_SIZE = 7
    const val PROP_PACK_SIZE = 8
    const val PROP_ATTRIBUTE = 9
    const val PROP_CREATION_TIME = 10
    const val PROP_ACCESS_TIME = 11
    const val PROP_MODIFICATION_TIME = 12
    const val PROP_SOLID = 13
    const val PROP_ENCRYPTED = 15
    const val PROP_METHOD = 22
    const val PROP_PHYSICAL_SIZE = 44
    const val PROP_POSIX_ATTRIBUTE = 53
    const val PROP_SYMLINK = 54
    const val PROP_ERROR = 55
    const val PROP_HARD_LINK = 91

    /** Returned by the `*Long` functions when the property is not defined. */
    const val UNDEFINED = Long.MIN_VALUE

    /** Directory holding the libraries when set (tests on a PC); the app's own libraries otherwise. */
    const val LIBRARY_DIRECTORY_PROPERTY = "matriarch.sevenzip.dir"

    init {
        val directory = System.getProperty(LIBRARY_DIRECTORY_PROPERTY)
        if (directory != null) {
            System.load("$directory/lib7zip.so")
            System.load("$directory/libsevenzipjni.so")
        } else {
            System.loadLibrary("7zip")
            System.loadLibrary("sevenzipjni")
        }
    }

    /** "name|extensions|1 if it can create archives" for each format of the library. */
    @JvmStatic
    external fun formats(): Array<String>

    /**
     * Opens an archive. [fileName] guides the choice of format (by extension); [formatName] forces one. Throws
     * [SevenZipException] (or what a callback threw).
     */
    @JvmStatic
    external fun open(
        input: SevenZipInput,
        fileName: String?,
        formatName: String?,
        callbacks: SevenZipCallbacks
    ): Long

    @JvmStatic
    external fun close(handle: Long)

    @JvmStatic
    external fun formatName(handle: Long): String

    @JvmStatic
    external fun itemCount(handle: Long): Int

    @JvmStatic
    external fun itemString(handle: Long, index: Int, propId: Int): String?

    /** Numbers, booleans (0/1) and times (100 ns ticks since 1601) alike; [UNDEFINED] when missing. */
    @JvmStatic
    external fun itemLong(handle: Long, index: Int, propId: Int): Long

    @JvmStatic
    external fun archiveString(handle: Long, propId: Int): String?

    @JvmStatic
    external fun archiveLong(handle: Long, propId: Int): Long

    /**
     * Creates an archive of format [formatName] (as in [formats], when it can create) into [output]. [propertyNames] and
     * [propertyValues] are 7-Zip's options: "x" level, "m" method, "he" encrypt names, "em" zip encryption, "s" solid,
     * "mt" threads... (an empty value is a flag). [password] encrypts when not null.
     */
    @JvmStatic
    external fun create(
        formatName: String,
        output: SevenZipSeekableOutput,
        source: SevenZipUpdateSource,
        propertyNames: Array<String>,
        propertyValues: Array<String>,
        password: String?,
        callbacks: SevenZipCallbacks
    )

    /** Extracts [indices] (all items if null) into [sink], or only tests them. Throws on failure. */
    @JvmStatic
    external fun extract(handle: Long, indices: IntArray?, test: Boolean, sink: SevenZipExtractSink): Int
}
