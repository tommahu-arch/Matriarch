/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.graphics.Typeface
import android.os.Build
import android.view.ViewGroup
import android.widget.TextView
import java.io.File
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/**
 * Applies the font chosen in the settings to text views, keeping their weight and italics. Views
 * that use a monospace font on purpose keep it.
 */
object FontHelper {
    private val cache = mutableMapOf<Triple<String, Boolean, Boolean>, Typeface>()

    private val family: String?
        get() = Settings.FONT.valueCompat.takeIf { it.isNotEmpty() && it != DEFAULT }

    fun apply(textView: TextView) {
        val family = family ?: return
        val old: Typeface = textView.typeface ?: return
        if (old === Typeface.MONOSPACE || isOurs(old)) {
            return
        }
        val bold = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            old.weight >= 600
        } else {
            old.isBold
        }
        val typeface = get(family, bold, old.isItalic)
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

    private fun isOurs(typeface: Typeface): Boolean =
        synchronized(cache) { cache.containsValue(typeface) }

    private fun get(family: String, bold: Boolean, italic: Boolean): Typeface =
        synchronized(cache) {
            cache.getOrPut(Triple(family, bold, italic)) { create(family, bold, italic) }
        }

    // Samsung's Typeface.create() returns the default font for a family name, or when deriving a
    // style from a family, so the system's font files are loaded directly where they exist.
    private fun create(family: String, bold: Boolean, italic: Boolean): Typeface {
        val files = FILES[family]?.let {
            listOf(
                when {
                    bold && italic -> it.boldItalic
                    bold -> it.bold
                    italic -> it.italic
                    else -> it.regular
                },
                it.regular
            )
        }.orEmpty()
        for (name in files.filterNotNull().distinct()) {
            val file = File("/system/fonts/$name")
            if (file.canRead()) {
                try {
                    return Typeface.createFromFile(file)
                } catch (e: Exception) {
                    // Try the next one.
                }
            }
        }
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return when (family) {
            "serif" -> Typeface.create(Typeface.SERIF, style)
            "monospace" -> Typeface.create(Typeface.MONOSPACE, style)
            else -> Typeface.create(family, style)
        }
    }

    private class Files(
        val regular: String,
        val bold: String? = null,
        val italic: String? = null,
        val boldItalic: String? = null
    )

    private val FILES = mapOf(
        "serif" to Files(
            "NotoSerif-Regular.ttf", "NotoSerif-Bold.ttf", "NotoSerif-Italic.ttf",
            "NotoSerif-BoldItalic.ttf"
        ),
        "monospace" to Files("DroidSansMono.ttf"),
        "casual" to Files("ComingSoon.ttf"),
        "cursive" to Files("DancingScript-Regular.ttf", "DancingScript-Bold.ttf")
    )

    const val DEFAULT = "default"
}
