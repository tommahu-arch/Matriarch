/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.theme.custom

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import me.zhanghai.android.files.app.defaultSharedPreferences
import me.zhanghai.android.files.theme.night.NightModeHelper

/**
 * Colours the user picked to replace the ones Material generates from the theme colour, one set
 * for the light and one for the dark theme. A role without a value is generated as usual.
 */
object CustomColors {
    /**
     * @property names the Material colour roles that take this colour
     * @property onNames the roles for text and icons on top of it, which get a readable colour
     */
    enum class Role(
        val id: String,
        val names: List<String>,
        val onNames: List<String> = emptyList()
    ) {
        BACKGROUND(
            "background",
            listOf("background", "surface", "surface_dim", "surface_container_lowest")
        ),
        PANELS(
            "panels",
            listOf(
                "surface_container", "surface_container_low", "surface_container_high",
                "surface_container_highest", "surface_bright"
            )
        ),
        // Not a generated colour: the file list's app bar, scrolled or not, which has no resource
        // to override, so it is applied by the app bar itself.
        APP_BAR("app_bar", emptyList()),
        HIGHLIGHT(
            "highlight",
            listOf("secondary_container", "primary_container"),
            listOf("on_secondary_container", "on_primary_container")
        ),
        ACCENT("accent", listOf("primary"), listOf("on_primary")),
        TEXT("text", listOf("on_surface", "on_background")),
        SECONDARY_TEXT("secondary_text", listOf("on_surface_variant"))
    }

    fun key(role: Role, night: Boolean): String =
        "key_custom_color_${if (night) "dark" else "light"}_${role.id}"

    fun get(role: Role, night: Boolean): Int? =
        defaultSharedPreferences.getString(key(role, night), null)?.let { AccentColor.parse(it) }

    /** Changes whenever any custom colour does. */
    fun signature(): String =
        Role.entries.joinToString(",") { role ->
            listOf(false, true).joinToString("/") { night ->
                defaultSharedPreferences.getString(key(role, night), "").orEmpty()
            }
        }

    fun reset() {
        defaultSharedPreferences.edit {
            for (role in Role.entries) {
                remove(key(role, false))
                remove(key(role, true))
            }
        }
    }

    fun isNight(context: Context): Boolean {
        var current = context
        while (current is ContextWrapper) {
            if (current is AppCompatActivity) {
                return NightModeHelper.isInNightMode(current)
            }
            current = current.baseContext
        }
        return (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    /** Dark or white, whichever reads better on the given colour. */
    fun readableOn(color: Int): Int =
        if (ColorUtils.calculateLuminance(color) > 0.4) 0xFF101410.toInt() else 0xFFFFFFFF.toInt()
}
