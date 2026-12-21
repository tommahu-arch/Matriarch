/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import me.zhanghai.android.files.file.MimeTypeIcon

/**
 * The colour of the page of the file icon (owner request 2026-12-20). The colours are the owner's Dematerialis
 * palette (paint.rs), light and mid shades only (contrast of at least 4.5 with the dark text, #081218; black, grey,
 * white and the magenta column have none). The type of the file picks the hue family and the extension picks the
 * shade in it, so .jpg and .png look related and .jpg and .jpeg stay apart. A file of no known type gets the neutral
 * [DEFAULT] (a near-white page; the capsule is always #E9F1F2). The choice only depends on the extension, so it is the same on every device and version.
 */
object FileIconColors {
    private val RED = intArrayOf(0xB8717C, 0xD4A199)
    private val ORANGE = intArrayOf(0xD67646, 0xC8986C, 0xEAAA73, 0xDBBA9D)
    private val YELLOW = intArrayOf(0xAEA278, 0xCCB96F, 0xD9BC49, 0xE7D797, 0xF6E49F)
    private val YELLOW_GREEN = intArrayOf(0x718D4A, 0x8DAA64, 0x93C756, 0x9ED949, 0xC5DF71)
    private val GREEN = intArrayOf(0x568E69, 0x669C6D, 0x6BA57E, 0x81CC8B, 0xA6DCAA)
    private val TEAL = intArrayOf(0x72A49A, 0x8AC2AE, 0x92CDB7, 0x83DFC1)
    private val CYAN = intArrayOf(0x798C90, 0x63A8AB, 0x91C3CE, 0x99CED9)
    private val SKY_BLUE = intArrayOf(0x6693A5, 0x82ABBC, 0x84CCEA)
    private val BLUE = intArrayOf(0x847FA1, 0x9190BA)
    private val VIOLET = intArrayOf(0xBBA7D6)
    private val PURPLE = intArrayOf(0x9B72A4, 0xB389C2)
    private val PINK = intArrayOf(0xA4728B, 0xC2769C, 0xD5B4C5)

    const val DEFAULT = 0xFFF7FBFB.toInt()

    /** The colour (opaque ARGB) for a file of this type and extension. */
    fun colorFor(type: MimeTypeIcon, extension: String): Int {
        if (type == MimeTypeIcon.GENERIC || type == MimeTypeIcon.DIRECTORY) {
            return DEFAULT
        }
        val hash = hash(extension.lowercase())
        val family = when (type) {
            MimeTypeIcon.IMAGE -> GREEN
            MimeTypeIcon.VIDEO -> RED
            MimeTypeIcon.AUDIO -> PURPLE
            MimeTypeIcon.ARCHIVE -> YELLOW
            MimeTypeIcon.APK -> YELLOW_GREEN
            MimeTypeIcon.PDF, MimeTypeIcon.DOCUMENT, MimeTypeIcon.TEXT, MimeTypeIcon.WORD, MimeTypeIcon.EBOOK ->
                SKY_BLUE
            MimeTypeIcon.SPREADSHEET, MimeTypeIcon.EXCEL -> TEAL
            MimeTypeIcon.PRESENTATION, MimeTypeIcon.POWERPOINT -> ORANGE
            MimeTypeIcon.CODE, MimeTypeIcon.CONFIG -> CYAN
            MimeTypeIcon.DATABASE, MimeTypeIcon.DISK_IMAGE, MimeTypeIcon.TORRENT -> BLUE
            MimeTypeIcon.CERTIFICATE, MimeTypeIcon.FONT, MimeTypeIcon.SUBTITLE -> VIOLET
            MimeTypeIcon.CALENDAR, MimeTypeIcon.CONTACT, MimeTypeIcon.EMAIL -> PINK
            MimeTypeIcon.GENERIC, MimeTypeIcon.DIRECTORY -> return DEFAULT
        }
        return 0xFF000000.toInt() or family[Math.floorMod(hash, family.size)]
    }

    /** FNV-1a over the UTF-8 bytes: defined once and for all, unlike a library's hashCode. */
    private fun hash(text: String): Int {
        var hash = 0x811C9DC5.toInt()
        for (byte in text.toByteArray(Charsets.UTF_8)) {
            hash = (hash xor (byte.toInt() and 0xFF)) * 0x01000193
        }
        return hash
    }
}
