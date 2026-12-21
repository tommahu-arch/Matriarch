/*
 * Copyright (c) 2020 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.file

import android.webkit.MimeTypeMap
import me.zhanghai.android.files.associations.FileAssociations
import me.zhanghai.android.files.compat.getMimeTypeFromExtensionCompat
import me.zhanghai.android.files.provider.common.PosixFileType
import me.zhanghai.android.files.util.asFileName
import me.zhanghai.android.files.util.asPathName

/** The first volume of a split archive, "name.7z.001" or "name.zip.001" (the other volumes are not archives to open). */
private val firstSevenZipVolume = Regex("""\.0{2,}1$""", RegexOption.IGNORE_CASE)

fun MimeType.Companion.guessFromPath(path: String): MimeType {
    val fileName = path.asPathName().fileName ?: return DIRECTORY
    if (firstSevenZipVolume.containsMatchIn(fileName.toString())) {
        return "application/x-7z-compressed".asMimeType()
    }
    return guessFromExtension(fileName.asFileName().singleExtension)
}

fun MimeType.Companion.guessFromExtension(extension: String): MimeType =
    FileAssociations.mimeTypeFor(extension) ?: guessFromExtensionBuiltIn(extension)

/** What Matriarch knows without the rules of Settings > File associations. */
fun MimeType.Companion.guessFromExtensionBuiltIn(extension: String): MimeType {
    val extension = extension.lowercase()
    return extensionToMimeTypeOverrideMap[extension]
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtensionCompat(extension)?.asMimeTypeOrNull()
        ?: GENERIC
}

// @see https://android.googlesource.com/platform/external/mime-support/+/master/mime.types
// @see https://android.googlesource.com/platform/frameworks/base/+/master/mime/java-res/android.mime.types
// @see http://www.iana.org/assignments/media-types/media-types.xhtml
// @see https://salsa.debian.org/debian/media-types/-/blob/master/mime.types
// @see /usr/share/mime/packages/freedesktop.org.xml
private val extensionToMimeTypeOverrideMap = mapOf(
    // Fixes
    "csv" to "text/csv", // Was "text/comma-separated-values"
    "sh" to "application/x-sh", // Was "text/x-sh"
    // Addition
    "bz" to "application/x-bzip",
    "bz2" to "application/x-bzip2",
    "z" to "application/x-compress",
    "lzma" to "application/x-lzma",
    "p7b" to "application/x-pkcs7-certificates",
    "spc" to "application/x-pkcs7-certificates", // Clashes with "chemical/x-galactic-spc"
    "ts" to "application/typescript", // Clashes with "video/mp2ts"
    "py3" to "text/x-python",
    "py3x" to "text/x-python",
    "pyx" to "text/x-python",
    "wsgi" to "text/x-python",
    "yml" to "application/yaml",
    "asm" to "text/x-asm",
    "s" to "text/x-asm",
    "cs" to "text/x-csharp",
    "azw" to "application/vnd.amazon.ebook",
    "ibooks" to "application/x-ibooks+zip",
    "msg" to "application/vnd.ms-outlook",
    "mkd" to "text/markdown",
    "conf" to "text/plain",
    "ini" to "text/plain",
    "list" to "text/plain",
    "log" to "text/plain",
    "prop" to "text/plain",
    "properties" to "text/plain",
    "rc" to "text/plain",
    // Matriarch additions, for the file type icons
    "srt" to "application/x-subrip",
    "vtt" to "text/vtt",
    "ass" to "text/x-ssa",
    "ssa" to "text/x-ssa",
    "torrent" to "application/x-bittorrent",
    "db" to "application/vnd.sqlite3",
    "db3" to "application/vnd.sqlite3",
    "sqlite" to "application/vnd.sqlite3",
    "sqlite3" to "application/vnd.sqlite3",
    "iso" to "application/x-iso9660-image",
    "img" to "application/x-raw-disk-image",
    "toml" to "application/toml",
    // Matriarch: archives (7-Zip and libarchive read them)
    "wim" to "application/x-ms-wim",
    "swm" to "application/x-ms-wim",
    "esd" to "application/x-ms-wim",
    "squashfs" to "application/x-squashfs",
    "sqfs" to "application/x-squashfs",
    "cramfs" to "application/x-cramfs",
    "arj" to "application/x-arj",
    "chm" to "application/vnd.ms-htmlhelp",
    "xar" to "application/x-xar",
    "dmg" to "application/x-apple-diskimage",
    "lzh" to "application/x-lha",
    "lha" to "application/x-lha",
    "tgz" to "application/x-compressed-tar",
    "taz" to "application/x-compressed-tar",
    "tbz" to "application/x-bzip-compressed-tar",
    "tbz2" to "application/x-bzip-compressed-tar",
    "tb2" to "application/x-bzip-compressed-tar",
    "txz" to "application/x-xz-compressed-tar",
    "tzst" to "application/x-zstd-compressed-tar",
    "br" to "application/x-brotli",
    "exe" to "application/x-msdownload",
    "msi" to "application/x-msi",
    "vhd" to "application/x-vhd",
    "vhdx" to "application/x-vhd"
).mapValues { it.value.asMimeType() }

fun MimeType.Companion.forSpecialPosixFileType(type: PosixFileType): MimeType? =
    specialPosixFileTypeToMimeTypeMap[type]

// See also https://developer.gnome.org/shared-mime-info-spec/
/** @see specialPosixFileTypeToNameResMap */
private val specialPosixFileTypeToMimeTypeMap = mapOf(
    PosixFileType.CHARACTER_DEVICE to "inode/chardevice",
    PosixFileType.BLOCK_DEVICE to "inode/blockdevice",
    PosixFileType.FIFO to "inode/fifo",
    PosixFileType.SYMBOLIC_LINK to "inode/symlink",
    PosixFileType.SOCKET to "inode/socket"
).mapValues { it.value.asMimeType() }

val MimeType.extension: String?
    // TODO: Add compat implementation as well.
    get() = MimeTypeMap.getSingleton().getExtensionFromMimeType(value)

val MimeType.intentType: String
    get() = intentMimeType.value

private val MimeType.intentMimeType: MimeType
    get() = mimeTypeToIntentMimeTypeMap[this] ?: this

private val mimeTypeToIntentMimeTypeMap = listOf(
    // Allows matching "text/*"
    "application/ecmascript" to "text/ecmascript",
    "application/javascript" to "text/javascript",
    "application/json" to "text/json",
    "application/typescript" to "text/typescript",
    "application/yaml" to "text/x-yaml",
    "application/x-sh" to "text/x-shellscript",
    "application/x-shellscript" to "text/x-shellscript",
    // Allows matching generic
    MimeType.GENERIC.value to MimeType.ANY.value
).associate { it.first.asMimeType() to it.second.asMimeType() }

val Collection<MimeType>.intentType: String
    get() {
        if (isEmpty()) {
            return MimeType.ANY.value
        }
        val intentMimeTypes = map { it.intentMimeType }
        val firstIntentMimeType = intentMimeTypes.first()
        if (intentMimeTypes.all { firstIntentMimeType.match(it) }) {
            return firstIntentMimeType.value
        }
        val wildcardIntentMimeType = MimeType.of(firstIntentMimeType.type, "*", null)
        if (intentMimeTypes.all { wildcardIntentMimeType.match(it) }) {
            return wildcardIntentMimeType.value
        }
        return MimeType.ANY.value
    }

/** The extensions of the built-in overrides, for listing what Matriarch knows. */
val builtInOverrideExtensions: Set<String>
    get() = extensionToMimeTypeOverrideMap.keys
