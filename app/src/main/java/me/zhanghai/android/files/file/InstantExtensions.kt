/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.file

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Time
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
    val pattern = Settings.DATE_FORMAT.valueCompat
    if (pattern != "system") {
        return formatWithPattern(pattern, Settings.DATE_SHOW_TIME.valueCompat)
    }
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

private fun Instant.formatWithPattern(pattern: String, showTime: Boolean): String {
    val fullPattern = if (showTime) "$pattern HH:mm" else pattern
    val formatter = cachedFormatter?.takeIf { it.first == fullPattern }?.second
        ?: DateTimeFormatter.ofPattern(fullPattern, Locale.getDefault())
            .also { cachedFormatter = fullPattern to it }
    // The month is upper case, as in 17-DEC-26.
    return formatter.withZone(ZoneId.systemDefault()).format(this).uppercase(Locale.getDefault())
}

fun Instant.formatLong(): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withZone(ZoneId.systemDefault())
        .format(this)
