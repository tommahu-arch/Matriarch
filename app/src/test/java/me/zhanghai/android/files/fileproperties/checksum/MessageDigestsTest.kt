/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import java.security.MessageDigest
import me.zhanghai.android.files.util.toHexString
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageDigestsTest {
    private fun hash(digest: MessageDigest, input: ByteArray, step: Int = input.size.coerceAtLeast(1)): String {
        var index = 0
        while (index < input.size) {
            val count = minOf(step, input.size - index)
            digest.update(input, index, count)
            index += count
        }
        return digest.digest().toHexString().lowercase()
    }

    private fun text(value: String) = value.toByteArray()

    @Test
    fun sha3() {
        assertEquals(
            "a7ffc6f8bf1ed76651c14756a061d662f580ff4de43b49fa82d80a4b80f8434a",
            hash(Sha3MessageDigest(32), text(""))
        )
        assertEquals(
            "3a985da74fe225b2045c172d6bd390bd855f086e3e9d525b46bfe24511431532",
            hash(Sha3MessageDigest(32), text("abc"))
        )
        assertEquals(
            "a69f73cca23a9ac5c8b567dc185a756e97c982164fe25859e0d1dcc1475c80a6" +
                "15b2123af1f5f94c11e3e9402c3ac558f500199d95b6d3e301758586281dcd26",
            hash(Sha3MessageDigest(64), text(""))
        )
    }

    @Test
    fun sha3MatchesJdkAcrossBlockBoundaries() {
        // The JDK has SHA-3 (the Android runtime does not guarantee it).
        for (length in listOf(1, 71, 72, 73, 135, 136, 137, 1000, 5000)) {
            val input = ByteArray(length) { (it * 31 + 7).toByte() }
            for ((bytes, name) in listOf(32 to "SHA3-256", 64 to "SHA3-512")) {
                val expected = hash(MessageDigest.getInstance(name), input)
                assertEquals("$name $length", expected, hash(Sha3MessageDigest(bytes), input))
                assertEquals("$name $length chunked", expected, hash(Sha3MessageDigest(bytes), input, 13))
            }
        }
    }

    @Test
    fun blake2b() {
        assertEquals(
            "786a02f742015903c6c6fd852552d272912f4740e15847618a86e217f71f5419" +
                "d25e1031afee585313896444934eb04b903a685b1448b755d56f701afe9be2ce",
            hash(Blake2bMessageDigest(), text(""))
        )
        assertEquals(
            "ba80a53f981c4d0d6a2797b69f12f6e94c212f14685ac4b74b12bb6fdbffa2d1" +
                "7d87c5392aab792dc252d5de4533cc9518d38aa8dbf1925ab92386edd4009923",
            hash(Blake2bMessageDigest(), text("abc"))
        )
    }

    @Test
    fun blake3() {
        assertEquals(
            "af1349b9f5f9a1a6a0404dea36dcc9499bcb25c9adc112b7cc9a93cae41f3262",
            hash(Blake3MessageDigest(), text(""))
        )
        assertEquals(
            "6437b3ac38465133ffb63b75273a8db548c558465d79db03fd359c6cd5bd9d85",
            hash(Blake3MessageDigest(), text("abc"))
        )
        // The official test vectors use the bytes 0, 1, ..., 250, 0, 1, ...
        assertEquals(
            "2d3adedff11b61f14c886e35afa036736dcd87a74d27b5c1510225d0f592e213",
            hash(Blake3MessageDigest(), ByteArray(1) { (it % 251).toByte() })
        )
        assertEquals(
            "d00278ae47eb27b34faecf67b4fe263f82d5412916c1ffd97c8cb7fb814b8444",
            hash(Blake3MessageDigest(), ByteArray(1025) { (it % 251).toByte() })
        )
    }

    @Test
    fun blake3IsIndependentOfHowTheInputIsSplit() {
        val input = ByteArray(100_000) { (it % 251).toByte() }
        val whole = hash(Blake3MessageDigest(), input)
        assertEquals(whole, hash(Blake3MessageDigest(), input, 1))
        assertEquals(whole, hash(Blake3MessageDigest(), input, 777))
    }

    @Test
    fun xxh64() {
        assertEquals("ef46db3751d8e999", hash(Xxh64MessageDigest(), text("")))
        assertEquals("44bc2cf5ad770999", hash(Xxh64MessageDigest(), text("abc")))
        val input = ByteArray(1000) { it.toByte() }
        assertEquals(hash(Xxh64MessageDigest(), input), hash(Xxh64MessageDigest(), input, 7))
    }

    @Test
    fun smallChecksums() {
        assertEquals("e3069283", hash(Crc32cMessageDigest(), text("123456789")))
        assertEquals("11e60398", hash(Adler32MessageDigest(), text("Wikipedia")))
    }

    @Test
    fun everyAlgorithmHasItsDeclaredLength() {
        ChecksumInfo.Algorithm.entries.forEach {
            assertEquals(it.name, it.hexLength, hash(it.createMessageDigest(), text("abc")).length)
        }
    }

    @Test
    fun extensionsIdentifyTheAlgorithm() {
        assertEquals(ChecksumInfo.Algorithm.BLAKE3, ChecksumFiles.algorithmOf("x.b3sum"))
        assertEquals(ChecksumInfo.Algorithm.BLAKE2B, ChecksumFiles.algorithmOf("x.b2sum"))
        assertEquals(ChecksumInfo.Algorithm.SHA3_256, ChecksumFiles.algorithmOf("x.SHA3-256"))
        assertEquals(ChecksumInfo.Algorithm.SHA512, ChecksumFiles.algorithmOf("x.sha512sum"))
    }
}
