/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.util.TypedValue
import android.widget.TextView
import me.zhanghai.android.files.R

/**
 * Sets the size of a text view to a percentage of the size its layout gave it, which is remembered
 * in a tag so that the percentage can change later.
 */
fun TextView.setTextSizePercent(percent: String) {
    val base = (getTag(R.id.base_text_size) as? Float)
        ?: textSize.also { setTag(R.id.base_text_size, it) }
    val factor = (percent.toIntOrNull()?.takeIf { it > 0 } ?: 100) / 100f
    setTextSize(TypedValue.COMPLEX_UNIT_PX, base * factor)
}
