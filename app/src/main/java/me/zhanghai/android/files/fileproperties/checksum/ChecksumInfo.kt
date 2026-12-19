/*
 * Copyright (c) 2024 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import androidx.annotation.StringRes
import me.zhanghai.android.files.R
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat
import java.security.MessageDigest

class ChecksumInfo(val checksums: Map<Algorithm, String>, val size: Long = 0) {
    enum class Algorithm(
        @StringRes val nameRes: Int,
        val extension: String,
        val hexLength: Int,
        /** Further extensions that select this algorithm when a checksum file is verified. */
        val aliases: List<String> = emptyList()
    ) {
        CRC32(R.string.file_properties_checksum_crc32, "crc32", 8, listOf("sfv")),
        CRC32C(R.string.file_properties_checksum_crc32c, "crc32c", 8),
        ADLER32(R.string.file_properties_checksum_adler32, "adler32", 8),
        XXH64(R.string.file_properties_checksum_xxh64, "xxh64", 16, listOf("xxh64sum")),
        MD5(R.string.file_properties_checksum_md5, "md5", 32, listOf("md5sum")),
        SHA1(R.string.file_properties_checksum_sha_1, "sha1", 40, listOf("sha1sum")),
        SHA224(R.string.file_properties_checksum_sha_224, "sha224", 56, listOf("sha224sum")),
        SHA256(R.string.file_properties_checksum_sha_256, "sha256", 64, listOf("sha256sum")),
        SHA384(R.string.file_properties_checksum_sha_384, "sha384", 96, listOf("sha384sum")),
        SHA512(R.string.file_properties_checksum_sha_512, "sha512", 128, listOf("sha512sum")),
        SHA3_256(
            R.string.file_properties_checksum_sha3_256, "sha3-256", 64, listOf("sha3-256sum")
        ),
        SHA3_512(
            R.string.file_properties_checksum_sha3_512, "sha3-512", 128, listOf("sha3-512sum")
        ),
        BLAKE2B(
            R.string.file_properties_checksum_blake2b, "b2", 128, listOf("b2sum", "blake2", "blake2b")
        ),
        BLAKE3(R.string.file_properties_checksum_blake3, "b3", 64, listOf("b3sum", "blake3"));

        fun createMessageDigest(): MessageDigest =
            when (this) {
                CRC32 -> Crc32MessageDigest()
                CRC32C -> Crc32cMessageDigest()
                ADLER32 -> Adler32MessageDigest()
                XXH64 -> Xxh64MessageDigest()
                MD5 -> MessageDigest.getInstance("MD5")
                SHA1 -> MessageDigest.getInstance("SHA-1")
                SHA224 -> MessageDigest.getInstance("SHA-224")
                SHA256 -> MessageDigest.getInstance("SHA-256")
                SHA384 -> MessageDigest.getInstance("SHA-384")
                SHA512 -> MessageDigest.getInstance("SHA-512")
                SHA3_256 -> Sha3MessageDigest(32)
                SHA3_512 -> Sha3MessageDigest(64)
                BLAKE2B -> Blake2bMessageDigest(64)
                BLAKE3 -> Blake3MessageDigest()
            }

        companion object {
            /**
             * The algorithms chosen in settings, in declaration order: shown in the properties and
             * offered when generating. Verifying a checksum file supports all of them.
             */
            fun enabled(): List<Algorithm> {
                val names = Settings.CHECKSUM_ALGORITHMS.valueCompat
                return entries.filter { it.name in names }.ifEmpty { listOf(SHA256) }
            }
        }
    }
}
