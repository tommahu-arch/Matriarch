/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.util.AttributeSet
import me.zhanghai.android.files.ui.FontCatalog
import rikka.preference.SimpleMenuPreference

/** A list of the fonts the device has, found when the screen is made. */
class FontPreference(context: Context, attrs: AttributeSet?) :
    SimpleMenuPreference(context, attrs) {
    init {
        val entries = FontCatalog.entries
        setEntries(entries.map { it.label }.toTypedArray())
        entryValues = entries.map { it.id }.toTypedArray()
    }
}
