package me.zhanghai.android.files.theme.custom

import androidx.annotation.ColorInt

/** The accent colour setting: "#RRGGBB", or [SYSTEM] for the system's dynamic colours. */
object AccentColor {
    const val SYSTEM = "system"

    private val HEX_REGEX = Regex("#?([0-9A-Fa-f]{6})")

    /** Returns the opaque colour for "RRGGBB" with an optional "#", or null for anything else. */
    @ColorInt
    fun parse(value: String): Int? {
        val hex = HEX_REGEX.matchEntire(value.trim())?.groupValues?.get(1) ?: return null
        return 0xFF000000.toInt() or hex.toInt(16)
    }

    fun format(@ColorInt color: Int): String = "#%06X".format(color and 0xFFFFFF)
}
