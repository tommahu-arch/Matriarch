/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import java.io.IOException
import java.io.InterruptedIOException
import java8.nio.file.Path
import me.zhanghai.android.files.provider.common.newInputStream
import me.zhanghai.android.files.util.toHexString

/**
 * Reading and writing of checksum files in the `sha256sum` format: one `hash  relative/path` line
 * per file, paths relative to the checksum file's directory and separated by `/`.
 */
object ChecksumFiles {
    const val BUFFER_SIZE = 256 * 1024

    private val extensionAlgorithms = mapOf(
        "crc32" to ChecksumInfo.Algorithm.CRC32,
        "sfv" to ChecksumInfo.Algorithm.CRC32,
        "md5" to ChecksumInfo.Algorithm.MD5,
        "md5sum" to ChecksumInfo.Algorithm.MD5,
        "sha1" to ChecksumInfo.Algorithm.SHA1,
        "sha1sum" to ChecksumInfo.Algorithm.SHA1,
        "sha256" to ChecksumInfo.Algorithm.SHA256,
        "sha256sum" to ChecksumInfo.Algorithm.SHA256,
        "sha512" to ChecksumInfo.Algorithm.SHA512,
        "sha512sum" to ChecksumInfo.Algorithm.SHA512
    )

    fun algorithmOf(fileName: String): ChecksumInfo.Algorithm? {
        val dotIndex = fileName.lastIndexOf('.')
        if (dotIndex <= 0) {
            return null
        }
        return extensionAlgorithms[fileName.substring(dotIndex + 1).lowercase()]
    }

    /** Replace a checksum extension of [name] with the one of [algorithm], or else append it. */
    fun withExtension(name: String, algorithm: ChecksumInfo.Algorithm): String {
        val base = if (algorithmOf(name) != null) name.substring(0, name.lastIndexOf('.')) else name
        return "$base.${algorithm.extension}"
    }

    fun formatLine(hash: String, relativePath: String): String {
        val escaped = relativePath.contains('\\') || relativePath.contains('\n')
        val name = if (escaped) {
            relativePath.replace("\\", "\\\\").replace("\n", "\\n")
        } else {
            relativePath
        }
        return (if (escaped) "\\" else "") + hash.lowercase() + "  " + name + "\n"
    }

    class Entry(val path: String, val hash: String)

    class ParseResult(val entries: List<Entry>, val malformedLineCount: Int)

    fun parse(text: String, algorithm: ChecksumInfo.Algorithm): ParseResult {
        val entries = mutableListOf<Entry>()
        var malformed = 0
        val hashPattern = Regex("([0-9a-fA-F]{${algorithm.hexLength}})")
        val gnuPattern = Regex("(\\\\)?${hashPattern.pattern} [ *](.+)")
        val sfvPattern = Regex("(.+?)\\s+${hashPattern.pattern}")
        for (rawLine in text.removePrefix("\uFEFF").lineSequence()) {
            val line = rawLine.trimEnd('\r')
            if (line.isBlank() || line.startsWith("#") || line.startsWith(";")) {
                continue
            }
            val gnu = gnuPattern.matchEntire(line)
            if (gnu != null) {
                val name = gnu.groupValues[3]
                entries += Entry(
                    if (gnu.groupValues[1].isNotEmpty()) unescape(name) else name,
                    gnu.groupValues[2].lowercase()
                )
                continue
            }
            val sfv = if (algorithm == ChecksumInfo.Algorithm.CRC32) {
                sfvPattern.matchEntire(line)
            } else {
                null
            }
            if (sfv != null) {
                entries += Entry(sfv.groupValues[1], sfv.groupValues[2].lowercase())
            } else {
                ++malformed
            }
        }
        return ParseResult(entries, malformed)
    }

    private fun unescape(name: String): String {
        val builder = StringBuilder()
        var index = 0
        while (index < name.length) {
            val char = name[index]
            if (char == '\\' && index + 1 < name.length) {
                when (name[index + 1]) {
                    '\\' -> builder.append('\\')
                    'n' -> builder.append('\n')
                    else -> builder.append(char).append(name[index + 1])
                }
                index += 2
            } else {
                builder.append(char)
                ++index
            }
        }
        return builder.toString()
    }
}

/**
 * Compute the checksums of this file in a single pass. Throws [InterruptedIOException] if the
 * thread is interrupted.
 */
@Throws(IOException::class)
fun Path.computeChecksums(
    algorithms: Collection<ChecksumInfo.Algorithm>,
    onProgress: ((Int) -> Unit)? = null
): Map<ChecksumInfo.Algorithm, String> {
    val messageDigests = algorithms.associateWith { it.createMessageDigest() }
    newInputStream().use { inputStream ->
        val buffer = ByteArray(ChecksumFiles.BUFFER_SIZE)
        while (true) {
            val readSize = inputStream.read(buffer)
            if (readSize == -1) {
                break
            }
            messageDigests.values.forEach { it.update(buffer, 0, readSize) }
            onProgress?.invoke(readSize)
            if (Thread.interrupted()) {
                throw InterruptedIOException()
            }
        }
    }
    return messageDigests.mapValues { it.value.digest().toHexString().lowercase() }
}
