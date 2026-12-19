/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import java.security.MessageDigest
import java.util.zip.Adler32

/** XXH64 with seed 0; the digest is the canonical (big-endian) form. */
class Xxh64MessageDigest : MessageDigest("XXH64") {
    private val buffer = ByteArray(32)
    private var bufferLength = 0
    private var total = 0L
    private var v1 = 0L
    private var v2 = 0L
    private var v3 = 0L
    private var v4 = 0L

    init {
        engineReset()
    }

    override fun engineUpdate(input: Byte) {
        engineUpdate(byteArrayOf(input), 0, 1)
    }

    override fun engineUpdate(input: ByteArray, offset: Int, length: Int) {
        total += length
        var index = offset
        val end = offset + length
        while (index < end) {
            val count = minOf(32 - bufferLength, end - index)
            System.arraycopy(input, index, buffer, bufferLength, count)
            bufferLength += count
            index += count
            if (bufferLength == 32) {
                v1 = round(v1, readLong(buffer, 0))
                v2 = round(v2, readLong(buffer, 8))
                v3 = round(v3, readLong(buffer, 16))
                v4 = round(v4, readLong(buffer, 24))
                bufferLength = 0
            }
        }
    }

    override fun engineDigest(): ByteArray {
        var h = if (total >= 32) {
            var acc = java.lang.Long.rotateLeft(v1, 1) + java.lang.Long.rotateLeft(v2, 7) +
                java.lang.Long.rotateLeft(v3, 12) + java.lang.Long.rotateLeft(v4, 18)
            acc = mergeRound(acc, v1)
            acc = mergeRound(acc, v2)
            acc = mergeRound(acc, v3)
            mergeRound(acc, v4)
        } else {
            P5
        }
        h += total
        var index = 0
        while (bufferLength - index >= 8) {
            h = h xor round(0, readLong(buffer, index))
            h = java.lang.Long.rotateLeft(h, 27) * P1 + P4
            index += 8
        }
        if (bufferLength - index >= 4) {
            val value = (buffer[index].toLong() and 0xFF) or
                ((buffer[index + 1].toLong() and 0xFF) shl 8) or
                ((buffer[index + 2].toLong() and 0xFF) shl 16) or
                ((buffer[index + 3].toLong() and 0xFF) shl 24)
            h = h xor (value * P1)
            h = java.lang.Long.rotateLeft(h, 23) * P2 + P3
            index += 4
        }
        while (index < bufferLength) {
            h = h xor ((buffer[index].toLong() and 0xFF) * P5)
            h = java.lang.Long.rotateLeft(h, 11) * P1
            ++index
        }
        h = h xor (h ushr 33)
        h *= P2
        h = h xor (h ushr 29)
        h *= P3
        h = h xor (h ushr 32)
        engineReset()
        return ByteArray(8) { (h ushr (56 - 8 * it)).toByte() }
    }

    override fun engineReset() {
        v1 = P1 + P2
        v2 = P2
        v3 = 0
        v4 = -P1
        bufferLength = 0
        total = 0
    }

    private fun round(acc: Long, input: Long): Long =
        java.lang.Long.rotateLeft(acc + input * P2, 31) * P1

    private fun mergeRound(acc: Long, value: Long): Long =
        (acc xor round(0, value)) * P1 + P4

    private fun readLong(bytes: ByteArray, offset: Int): Long {
        var value = 0L
        for (byte in 7 downTo 0) {
            value = (value shl 8) or (bytes[offset + byte].toLong() and 0xFF)
        }
        return value
    }

    companion object {
        private const val P1 = -7046029288634856825L // 0x9E3779B185EBCA87
        private const val P2 = -4417276706812531889L // 0xC2B2AE3D27D4EB4F
        private const val P3 = 1609587929392839161L // 0x165667B19E3779F9
        private const val P4 = -8796714831421723037L // 0x85EBCA77C2B2AE63
        private const val P5 = 2870177450012600261L // 0x27D4EB2F165667C5
    }
}

/** CRC-32C (Castagnoli), written out because `java.util.zip.CRC32C` needs API 24. */
class Crc32cMessageDigest : MessageDigest("CRC32C") {
    private var crc = -1

    override fun engineUpdate(input: Byte) {
        crc = TABLE[(crc xor input.toInt()) and 0xFF] xor (crc ushr 8)
    }

    override fun engineUpdate(input: ByteArray, offset: Int, length: Int) {
        var value = crc
        for (index in offset until offset + length) {
            value = TABLE[(value xor input[index].toInt()) and 0xFF] xor (value ushr 8)
        }
        crc = value
    }

    override fun engineDigest(): ByteArray {
        val value = crc.inv()
        engineReset()
        return intToBytes(value)
    }

    override fun engineReset() {
        crc = -1
    }

    companion object {
        private val TABLE = IntArray(256) {
            var value = it
            repeat(8) { value = if ((value and 1) != 0) (value ushr 1) xor 0x82F63B78.toInt() else value ushr 1 }
            value
        }
    }
}

class Adler32MessageDigest : MessageDigest("Adler32") {
    private val adler = Adler32()

    override fun engineUpdate(input: Byte) {
        adler.update(input.toInt())
    }

    override fun engineUpdate(input: ByteArray, offset: Int, length: Int) {
        adler.update(input, offset, length)
    }

    override fun engineDigest(): ByteArray {
        val value = adler.value.toInt()
        adler.reset()
        return intToBytes(value)
    }

    override fun engineReset() {
        adler.reset()
    }
}

private fun intToBytes(value: Int): ByteArray =
    ByteArray(4) { (value ushr (24 - 8 * it)).toByte() }
