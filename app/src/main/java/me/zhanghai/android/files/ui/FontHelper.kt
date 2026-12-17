/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.graphics.Typeface
import android.os.Build
import android.view.ViewGroup
import android.widget.TextView
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/**
 * Applies the font chosen in the settings to text views, keeping their weight and italics. Views
 * that use a monospace font on purpose keep it.
 */
object FontHelper {
    private val cache = mutableMapOf<Triple<String, Int, Boolean>, Typeface>()

    private val family: String?
        get() = Settings.FONT.valueCompat.takeIf { it.isNotEmpty() && it != DEFAULT }

    fun apply(textView: TextView) {
        val family = family ?: return
        val old: Typeface? = textView.typeface
        if (old != null && old === Typeface.create("monospace", old.style)) {
            return
        }
        val weight = when {
            old == null -> 400
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> old.weight
            old.isBold -> 700
            else -> 400
        }
        val typeface = get(family, weight, old?.isItalic ?: false)
        if (old !== typeface) {
            textView.typeface = typeface
        }
    }

    /** Apply to the direct text view children, such as the title and subtitle of a toolbar. */
    fun applyToChildren(viewGroup: ViewGroup) {
        if (family == null) {
            return
        }
        for (index in 0 until viewGroup.childCount) {
            (viewGroup.getChildAt(index) as? TextView)?.let { apply(it) }
        }
    }

    private fun get(family: String, weight: Int, italic: Boolean): Typeface =
        synchronized(cache) {
            cache.getOrPut(Triple(family, weight, italic)) {
                val base = Typeface.create(family, Typeface.NORMAL)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    Typeface.create(base, weight, italic)
                } else {
                    val bold = weight >= 600
                    Typeface.create(
                        base,
                        when {
                            bold && italic -> Typeface.BOLD_ITALIC
                            bold -> Typeface.BOLD
                            italic -> Typeface.ITALIC
                            else -> Typeface.NORMAL
                        }
                    )
                }
            }
        }

    const val DEFAULT = "default"
}
