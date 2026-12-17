/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.file

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Time
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/* @see com.android.documentsui.base.Shared#formatTime(Context, long) */
@Suppress("DEPRECATION")
fun Instant.formatShort(context: Context): String {
    val pattern = Settings.DATE_FORMAT.valueCompat.trim()
    if (pattern.isNotEmpty()) {
        formatWithPattern(pattern, Settings.DATE_UPPERCASE.valueCompat)?.let { return it }
    }
    // An empty or invalid pattern falls back to the system's format.
    val time = toEpochMilli()
    val then = Time().apply { set(time) }
    val now = Time().apply { setToNow() }
    val flags = DateUtils.FORMAT_NO_NOON or DateUtils.FORMAT_NO_MIDNIGHT or
        DateUtils.FORMAT_ABBREV_ALL or when {
            then.year != now.year -> DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_DATE
            then.yearDay != now.yearDay -> DateUtils.FORMAT_SHOW_DATE
            else -> DateUtils.FORMAT_SHOW_TIME
        }
    return DateUtils.formatDateTime(context, time, flags)
}

private var cachedFormatter: Pair<String, DateTimeFormatter>? = null

/** Format with a `DateTimeFormatter` pattern, or return null if the pattern is invalid. */
fun Instant.formatWithPattern(pattern: String, uppercase: Boolean): String? {
    val formatter = cachedFormatter?.takeIf { it.first == pattern }?.second
        ?: try {
            DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
        } catch (e: IllegalArgumentException) {
            return null
        }.also { cachedFormatter = pattern to it }
    val formatted = try {
        formatter.withZone(ZoneId.systemDefault()).format(this)
    } catch (e: DateTimeException) {
        return null
    }
    return if (uppercase) formatted.uppercase(Locale.getDefault()) else formatted
}

fun Instant.formatLong(): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withZone(ZoneId.systemDefault())
        .format(this)
