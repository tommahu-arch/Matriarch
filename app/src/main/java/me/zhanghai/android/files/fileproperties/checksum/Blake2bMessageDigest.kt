/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import java.security.MessageDigest

/** BLAKE2b (RFC 7693) without a key, with an output of [outputLength] bytes (`b2sum`: 64). */
class Blake2bMessageDigest(private val outputLength: Int = 64) :
    MessageDigest("BLAKE2b-${outputLength * 8}") {
    private val h = LongArray(8)
    private val buffer = ByteArray(128)
    private var bufferLength = 0
    private var counter = 0L
    private val v = LongArray(16)
    private val m = LongArray(16)

    init {
        engineReset()
    }

    override fun engineUpdate(input: Byte) {
        if (bufferLength == 128) {
            flush(false)
        }
        buffer[bufferLength++] = input
    }

    override fun engineUpdate(input: ByteArray, offset: Int, length: Int) {
        var index = offset
        val end = offset + length
        while (index < end) {
            // The last block is only compressed in digest(), when it is known to be the last.
            if (bufferLength == 128) {
                flush(false)
            }
            val count = minOf(128 - bufferLength, end - index)
            System.arraycopy(input, index, buffer, bufferLength, count)
            bufferLength += count
            index += count
        }
    }

    private fun flush(last: Boolean) {
        counter += bufferLength
        buffer.fill(0, bufferLength, 128)
        compress(last)
        bufferLength = 0
    }

    override fun engineDigest(): ByteArray {
        flush(true)
        val output = ByteArray(outputLength) { (h[it / 8] ushr (8 * (it % 8))).toByte() }
        engineReset()
        return output
    }

    override fun engineReset() {
        IV.copyInto(h)
        h[0] = h[0] xor 0x01010000L xor outputLength.toLong()
        bufferLength = 0
        counter = 0
    }

    private fun compress(last: Boolean) {
        for (i in 0 until 16) {
            var value = 0L
            for (byte in 7 downTo 0) {
                value = (value shl 8) or (buffer[i * 8 + byte].toLong() and 0xFF)
            }
            m[i] = value
        }
        for (i in 0 until 8) {
            v[i] = h[i]
            v[i + 8] = IV[i]
        }
        v[12] = v[12] xor counter
        if (last) {
            v[14] = v[14].inv()
        }
        for (round in 0 until 12) {
            val s = SIGMA[round % 10]
            g(0, 4, 8, 12, m[s[0]], m[s[1]])
            g(1, 5, 9, 13, m[s[2]], m[s[3]])
            g(2, 6, 10, 14, m[s[4]], m[s[5]])
            g(3, 7, 11, 15, m[s[6]], m[s[7]])
            g(0, 5, 10, 15, m[s[8]], m[s[9]])
            g(1, 6, 11, 12, m[s[10]], m[s[11]])
            g(2, 7, 8, 13, m[s[12]], m[s[13]])
            g(3, 4, 9, 14, m[s[14]], m[s[15]])
        }
        for (i in 0 until 8) {
            h[i] = h[i] xor v[i] xor v[i + 8]
        }
    }

    private fun g(a: Int, b: Int, c: Int, d: Int, x: Long, y: Long) {
        v[a] = v[a] + v[b] + x
        v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 32)
        v[c] = v[c] + v[d]
        v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 24)
        v[a] = v[a] + v[b] + y
        v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 16)
        v[c] = v[c] + v[d]
        v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 63)
    }

    companion object {
        private val IV = ulongArrayOf(
            0x6a09e667f3bcc908uL, 0xbb67ae8584caa73buL, 0x3c6ef372fe94f82buL,
            0xa54ff53a5f1d36f1uL, 0x510e527fade682d1uL, 0x9b05688c2b3e6c1fuL,
            0x1f83d9abfb41bd6buL, 0x5be0cd19137e2179uL
        ).map { it.toLong() }.toLongArray()

        private val SIGMA = arrayOf(
            intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
            intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
            intArrayOf(11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4),
            intArrayOf(7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8),
            intArrayOf(9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13),
            intArrayOf(2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9),
            intArrayOf(12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11),
            intArrayOf(13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10),
            intArrayOf(6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5),
            intArrayOf(10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0)
        )
    }
}
