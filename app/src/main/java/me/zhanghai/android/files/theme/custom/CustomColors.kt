/*
 * Copyright (c) 2026 tommahu and Claude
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
        // Also applied by the app (AddButtonStyle): the [+] button of the file list.
        ADD_BUTTON("add_button", emptyList()),
        // Applied through the colorFolder theme attribute (CustomThemeHelper): the folder icon.
        FOLDER("folder", emptyList()),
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

    /**
     * The colours Matriarch ships with (the owner's own, dark theme only except the folder colour), used until the user
     * changes a role. A role the user set to "Auto" is stored as empty and stays generated.
     */
    private val defaults = mapOf(
        key(Role.BACKGROUND, true) to "#081218",
        key(Role.PANELS, true) to "#242C25",
        key(Role.APP_BAR, true) to "#242C25",
        key(Role.HIGHLIGHT, true) to "#6BA57E",
        key(Role.ACCENT, true) to "#6BA57E",
        key(Role.TEXT, true) to "#FFFFFF",
        key(Role.SECONDARY_TEXT, true) to "#ADAFAA",
        key(Role.FOLDER, true) to "#668BA6",
        key(Role.FOLDER, false) to "#668BA6"
    )

    /** The stored value, or the shipped default if the user never changed it; empty is "Auto". */
    fun stringValue(key: String): String =
        defaultSharedPreferences.getString(key, null) ?: defaults[key].orEmpty()

    fun get(role: Role, night: Boolean): Int? =
        AccentColor.parse(stringValue(key(role, night)))

    /** Changes whenever any custom colour does. */
    fun signature(): String =
        Role.entries.joinToString(",") { role ->
            listOf(false, true).joinToString("/") { night ->
                stringValue(key(role, night))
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
