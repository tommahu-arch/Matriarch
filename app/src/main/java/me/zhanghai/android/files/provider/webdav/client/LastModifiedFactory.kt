/*
 * Copyright (c) 2026 tommahu and Claude
 *
 * This file is part of Matriarch and is licensed under the GPL-3.0.
 */

package me.zhanghai.android.files.provider.webdav.client

import at.bitfire.dav4jvm.HttpUtils
import at.bitfire.dav4jvm.Property
import at.bitfire.dav4jvm.PropertyFactory
import at.bitfire.dav4jvm.property.webdav.GetLastModified
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.xmlpull.v1.XmlPullParser

/**
 * Replaces dav4jvm's parser of `getlastmodified`. Its formatter (`EEE, dd MMM yyyy HH:mm:ss ZZZZ`)
 * failed on every date whose weekday is Monday on our devices (found with rclone's Google Drive
 * remote, 2026-12-21: all Mondays showed 01-Jan-70), so the weekday is ignored here and the
 * fields are read directly. Falls back to dav4jvm's own parser for other formats.
 */
object LastModifiedFactory : PropertyFactory {
    private val RFC1123 = Regex(
        """^\s*(?:[A-Za-z]+,\s*)?(\d{1,2})[ -]([A-Za-z]{3})[A-Za-z]*[ -](\d{2,4})\s+(\d{1,2}):(\d{2})(?::(\d{2}))?\s*(GMT|UTC|UT|Z|[+-]\d{2}:?\d{2})?\s*$"""
    )
    private val MONTHS = listOf(
        "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"
    )

    override fun getName(): Property.Name = GetLastModified.NAME

    override fun create(parser: XmlPullParser): Property =
        GetLastModified(parse(parser.nextText()))

    internal fun parse(text: String?): Instant? {
        if (text.isNullOrBlank()) {
            return null
        }
        val match = RFC1123.matchEntire(text)
        if (match != null) {
            try {
                val (day, monthName, yearText, hour, minute, second, zone) = match.destructured
                val month = MONTHS.indexOf(monthName.lowercase()) + 1
                if (month > 0) {
                    var year = yearText.toInt()
                    if (yearText.length == 2) {
                        year += if (year >= 70) 1900 else 2000
                    }
                    val local = LocalDateTime.of(
                        year, month, day.toInt(), hour.toInt(), minute.toInt(),
                        if (second.isEmpty()) 0 else second.toInt()
                    )
                    val offset = if (zone.isEmpty() || zone[0] !in "+-") {
                        ZoneOffset.UTC
                    } else {
                        val digits = zone.substring(1).replace(":", "")
                        val seconds = digits.substring(0, 2).toInt() * 3600 +
                            digits.substring(2).toInt() * 60
                        ZoneOffset.ofTotalSeconds(if (zone[0] == '-') -seconds else seconds)
                    }
                    return local.toInstant(offset)
                }
            } catch (_: Exception) {
                // Fall through to dav4jvm's parser.
            }
        }
        return HttpUtils.parseDate(text)
    }
}
