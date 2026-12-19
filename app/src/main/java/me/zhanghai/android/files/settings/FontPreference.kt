/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.util.AttributeSet
import androidx.preference.ListPreference
import me.zhanghai.android.files.ui.FontCatalog

/** A list of the fonts the device has, found when the screen is made. */
class FontPreference(context: Context, attrs: AttributeSet?) :
    ListPreference(context, attrs) {
    init {
        val entries = FontCatalog.entries
        setEntries(entries.map { it.label }.toTypedArray())
        entryValues = entries.map { it.id }.toTypedArray()
    }
}
