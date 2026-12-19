/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import java.security.MessageDigest

/** BLAKE3 in its plain hashing mode with the default 32 byte output. */
class Blake3MessageDigest : MessageDigest("BLAKE3") {
    private var chunkCv = IV.copyOf()
    private var chunkCounter = 0L
    private val block = ByteArray(BLOCK_LENGTH)
    private var blockLength = 0
    private var blocksCompressed = 0
    private val stack = ArrayList<IntArray>()
    private val words = IntArray(16)
    private val state = IntArray(16)

    override fun engineUpdate(input: Byte) {
        engineUpdate(byteArrayOf(input), 0, 1)
    }

    override fun engineUpdate(input: ByteArray, offset: Int, length: Int) {
        var index = offset
        val end = offset + length
        while (index < end) {
            if (chunkLength() == CHUNK_LENGTH) {
                // The chunk is full and more input follows, so it is not the last one.
                val cv = compressChunkEnd(0)
                ++chunkCounter
                var totalChunks = chunkCounter
                var newCv = cv
                while ((totalChunks and 1L) == 0L) {
                    newCv = parentCv(stack.removeAt(stack.size - 1), newCv, 0)
                    totalChunks = totalChunks shr 1
                }
                stack += newCv
                chunkCv = IV.copyOf()
                blockLength = 0
                blocksCompressed = 0
                block.fill(0)
            }
            if (blockLength == BLOCK_LENGTH) {
                loadWords()
                val out = compress(chunkCv, chunkCounter, BLOCK_LENGTH, chunkStart())
                for (i in 0 until 8) chunkCv[i] = out[i]
                ++blocksCompressed
                blockLength = 0
                block.fill(0)
            }
            val count = minOf(BLOCK_LENGTH - blockLength, end - index)
            System.arraycopy(input, index, block, blockLength, count)
            blockLength += count
            index += count
        }
    }

    private fun chunkLength(): Int = BLOCK_LENGTH * blocksCompressed + blockLength

    private fun chunkStart(): Int = if (blocksCompressed == 0) CHUNK_START else 0

    private fun loadWords() {
        for (i in 0 until 16) {
            words[i] = (block[4 * i].toInt() and 0xFF) or
                ((block[4 * i + 1].toInt() and 0xFF) shl 8) or
                ((block[4 * i + 2].toInt() and 0xFF) shl 16) or
                ((block[4 * i + 3].toInt() and 0xFF) shl 24)
        }
    }

    /** The chaining value of the current chunk, with [extraFlags] (ROOT only for the output). */
    private fun compressChunkEnd(extraFlags: Int): IntArray {
        loadWords()
        val out = compress(chunkCv, chunkCounter, blockLength, chunkStart() or CHUNK_END or extraFlags)
        return IntArray(8) { out[it] }
    }

    private fun parentCv(left: IntArray, right: IntArray, extraFlags: Int): IntArray {
        left.copyInto(words, 0)
        right.copyInto(words, 8)
        val out = compress(IV, 0, BLOCK_LENGTH, PARENT or extraFlags)
        return IntArray(8) { out[it] }
    }

    override fun engineDigest(): ByteArray {
        var remaining = stack.size
        val result: IntArray
        if (remaining == 0) {
            result = compressChunkEnd(ROOT)
        } else {
            var cv = compressChunkEnd(0)
            while (remaining > 1) {
                --remaining
                cv = parentCv(stack[remaining], cv, 0)
            }
            result = parentCv(stack[0], cv, ROOT)
        }
        val output = ByteArray(32) { (result[it / 4] ushr (8 * (it % 4))).toByte() }
        engineReset()
        return output
    }

    override fun engineReset() {
        chunkCv = IV.copyOf()
        chunkCounter = 0
        blockLength = 0
        blocksCompressed = 0
        block.fill(0)
        stack.clear()
    }

    /** Compresses [words]; the first 8 words of the result are the new chaining value. */
    private fun compress(cv: IntArray, counter: Long, length: Int, flags: Int): IntArray {
        val v = state
        for (i in 0 until 8) v[i] = cv[i]
        for (i in 0 until 4) v[8 + i] = IV[i]
        v[12] = counter.toInt()
        v[13] = (counter ushr 32).toInt()
        v[14] = length
        v[15] = flags
        val m = words.copyOf()
        for (round in 0 until 7) {
            g(v, 0, 4, 8, 12, m[0], m[1])
            g(v, 1, 5, 9, 13, m[2], m[3])
            g(v, 2, 6, 10, 14, m[4], m[5])
            g(v, 3, 7, 11, 15, m[6], m[7])
            g(v, 0, 5, 10, 15, m[8], m[9])
            g(v, 1, 6, 11, 12, m[10], m[11])
            g(v, 2, 7, 8, 13, m[12], m[13])
            g(v, 3, 4, 9, 14, m[14], m[15])
            if (round < 6) {
                val permuted = IntArray(16) { m[PERMUTATION[it]] }
                permuted.copyInto(m)
            }
        }
        for (i in 0 until 8) {
            v[i] = v[i] xor v[i + 8]
            v[i + 8] = v[i + 8] xor cv[i]
        }
        return v
    }

    private fun g(v: IntArray, a: Int, b: Int, c: Int, d: Int, x: Int, y: Int) {
        v[a] = v[a] + v[b] + x
        v[d] = Integer.rotateRight(v[d] xor v[a], 16)
        v[c] = v[c] + v[d]
        v[b] = Integer.rotateRight(v[b] xor v[c], 12)
        v[a] = v[a] + v[b] + y
        v[d] = Integer.rotateRight(v[d] xor v[a], 8)
        v[c] = v[c] + v[d]
        v[b] = Integer.rotateRight(v[b] xor v[c], 7)
    }

    companion object {
        private const val BLOCK_LENGTH = 64
        private const val CHUNK_LENGTH = 1024
        private const val CHUNK_START = 1
        private const val CHUNK_END = 2
        private const val PARENT = 4
        private const val ROOT = 8

        private val IV = intArrayOf(
            0x6A09E667, 0xBB67AE85.toInt(), 0x3C6EF372, 0xA54FF53A.toInt(),
            0x510E527F, 0x9B05688C.toInt(), 0x1F83D9AB, 0x5BE0CD19
        )
        private val PERMUTATION = intArrayOf(2, 6, 3, 10, 7, 0, 4, 13, 1, 11, 12, 5, 9, 14, 15, 8)
    }
}
