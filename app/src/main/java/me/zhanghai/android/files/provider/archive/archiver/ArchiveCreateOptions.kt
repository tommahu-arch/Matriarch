/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.archiver

/** The formats the "Create archive" dialog offers. */
enum class ArchiveFormat(val extension: String) {
    ZIP("zip"),
    SEVEN_Z("7z"),
    TAR_GZ("tar.gz"),
    TAR_BZ2("tar.bz2"),
    TAR_XZ("tar.xz"),
    TAR_ZST("tar.zst");

    /** Made by 7-Zip when its libraries are there; the tar formats are made by libarchive. */
    val isSevenZipFormat: Boolean
        get() = this == ZIP || this == SEVEN_Z

    val supportsPassword: Boolean
        get() = isSevenZipFormat

    /** Zip cannot hide file names, 7z can. */
    val supportsNameEncryption: Boolean
        get() = this == SEVEN_Z

    val supportsSolid: Boolean
        get() = this == SEVEN_Z

    val supportsStore: Boolean
        get() = isSevenZipFormat

    /** The methods that can be chosen; the first is the default (empty in the options). */
    val methods: List<String>
        get() = when (this) {
            ZIP -> listOf("Deflate", "Deflate64", "BZip2", "LZMA", "PPMd")
            SEVEN_Z -> listOf("LZMA2", "LZMA", "PPMd", "BZip2", "Deflate")
            else -> emptyList()
        }

    val sevenZipName: String?
        get() = when (this) {
            ZIP -> "zip"
            SEVEN_Z -> "7z"
            else -> null
        }

    companion object {
        fun fromName(name: String?): ArchiveFormat? = values().firstOrNull { it.name == name }
    }
}

/** Encryption of a zip archive: the two AES strengths that other tools read, and the old ZipCrypto. */
enum class ZipEncryption(val sevenZipValue: String) {
    AES256("AES256"),
    AES128("AES128"),
    ZIP_CRYPTO("ZipCrypto");

    companion object {
        fun fromName(name: String?): ZipEncryption? = values().firstOrNull { it.name == name }
    }
}

/**
 * What the user chose in the "Create archive" dialog. [level] is 0 (store) to 9 (ultra). The password is never
 * written down: [serialize] leaves it out.
 */
data class ArchiveCreateOptions(
    val format: ArchiveFormat = ArchiveFormat.ZIP,
    val level: Int = 5,
    /** Empty for the format's default. */
    val method: String = "",
    val solid: Boolean = true,
    val password: String? = null,
    val encryption: ZipEncryption = ZipEncryption.AES256,
    val encryptNames: Boolean = false,
    /** In bytes; 0 for a single file. */
    val volumeSize: Long = 0,
    val verify: Boolean = true
) {
    val isEncrypted: Boolean
        get() = password != null && format.supportsPassword

    /** 7-Zip's options ("x" level, "m" method, "s" solid, "em" zip encryption, "he" names). */
    fun sevenZipProperties(): Map<String, String> {
        require(format.isSevenZipFormat)
        val properties = linkedMapOf("x" to level.coerceIn(0, 9).toString())
        if (method.isNotEmpty() && level > 0 && method in format.methods) {
            properties["m"] = method
        }
        if (format.supportsSolid && level > 0) {
            properties["s"] = if (solid) "on" else "off"
        }
        if (isEncrypted) {
            if (format == ArchiveFormat.ZIP) {
                properties["em"] = encryption.sevenZipValue
            } else if (encryptNames) {
                properties["he"] = "on"
            }
        }
        return properties
    }

    /** The level libarchive's compression filters understand (zstd goes up to 22). */
    fun filterLevel(): Int = when (format) {
        ArchiveFormat.TAR_ZST -> when {
            level <= 1 -> 1
            level <= 3 -> 3
            level <= 5 -> 6
            level <= 7 -> 12
            else -> 19
        }
        else -> level.coerceIn(1, 9)
    }

    /** One `key=value` per line, for the remembered choices. */
    fun serialize(): String = buildString {
        appendLine("format=${format.name}")
        appendLine("level=$level")
        appendLine("method=$method")
        appendLine("solid=$solid")
        appendLine("encryption=${encryption.name}")
        appendLine("encryptNames=$encryptNames")
        appendLine("volumeSize=$volumeSize")
        appendLine("verify=$verify")
    }

    companion object {
        /** Reads what [serialize] wrote; anything missing or unreadable stays at its default. */
        fun parse(text: String?): ArchiveCreateOptions {
            val values = text.orEmpty().lineSequence().mapNotNull { line ->
                val index = line.indexOf('=')
                if (index > 0) line.substring(0, index) to line.substring(index + 1) else null
            }.toMap()
            val defaults = ArchiveCreateOptions()
            val format = ArchiveFormat.fromName(values["format"]) ?: defaults.format
            return ArchiveCreateOptions(
                format = format,
                level = values["level"]?.toIntOrNull()?.coerceIn(0, 9) ?: defaults.level,
                method = values["method"]?.takeIf { it in format.methods }.orEmpty(),
                solid = values["solid"]?.toBooleanStrictOrNull() ?: defaults.solid,
                encryption = ZipEncryption.fromName(values["encryption"]) ?: defaults.encryption,
                encryptNames = values["encryptNames"]?.toBooleanStrictOrNull() ?: defaults.encryptNames,
                volumeSize = values["volumeSize"]?.toLongOrNull()?.coerceAtLeast(0) ?: defaults.volumeSize,
                verify = values["verify"]?.toBooleanStrictOrNull() ?: defaults.verify
            )
        }
    }
}
