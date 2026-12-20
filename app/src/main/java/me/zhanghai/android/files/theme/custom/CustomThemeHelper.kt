/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.theme.custom

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.ColorResourcesOverride
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.google.android.material.color.MaterialColors
import me.zhanghai.android.files.R
import me.zhanghai.android.files.compat.recreateCompat
import me.zhanghai.android.files.compat.setThemeCompat
import me.zhanghai.android.files.compat.themeResIdCompat
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.theme.night.NightModeHelper
import me.zhanghai.android.files.util.SimpleActivityLifecycleCallbacks
import me.zhanghai.android.files.util.valueCompat

object CustomThemeHelper {
    private val activityThemes = mutableMapOf<Activity, ActivityTheme>()

    fun initialize(application: Application) {
        application.registerActivityLifecycleCallbacks(object : SimpleActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                check(activityThemes.containsKey(activity)) {
                    "Activity must extend AppActivity: $activity"
                }
            }

            override fun onActivityDestroyed(activity: Activity) {
                activityThemes.remove(activity)
            }
        })
    }

    fun apply(activity: Activity) {
        val baseThemeRes = activity.themeResIdCompat
        val accentColor = Settings.ACCENT_COLOR.valueCompat
        activityThemes[activity] =
            ActivityTheme(baseThemeRes, accentColor, CustomColors.signature())
        val customThemeRes = getCustomThemeRes(baseThemeRes, activity)
        activity.setThemeCompat(customThemeRes)
        applyAccentColor(activity, accentColor)
        applyCustomColors(activity)
    }

    fun sync() {
        for ((activity, theme) in activityThemes) {
            val currentThemeRes = activity.themeResIdCompat
            val customThemeRes = getCustomThemeRes(theme.baseThemeRes, activity)
            val isAccentColorChanged = theme.accentColor != Settings.ACCENT_COLOR.valueCompat
                || theme.customColors != CustomColors.signature()
            if (currentThemeRes != customThemeRes || isAccentColorChanged) {
                // Ignore ".Black" theme changes when not in night mode.
                if (!isAccentColorChanged
                    && !NightModeHelper.isInNightMode(activity as AppCompatActivity)
                    && isBlackThemeChange(currentThemeRes, customThemeRes, activity)) {
                    continue
                }
                if (activity is OnThemeChangedListener) {
                    (activity as OnThemeChangedListener).onThemeChanged(customThemeRes)
                } else {
                    activity.recreateCompat()
                }
            }
        }
    }

    private fun getCustomThemeRes(@StyleRes baseThemeRes: Int, context: Context): Int {
        val resources = context.resources
        val baseThemeName = resources.getResourceName(baseThemeRes)
        val defaultThemeName = resources.getResourceEntryName(R.style.Theme_MaterialFiles)
        val material3ThemeName =
            resources.getResourceEntryName(R.style.Theme_MaterialFiles_Material3)
        val customThemeName = baseThemeName.replace(defaultThemeName, material3ThemeName) +
            if (Settings.BLACK_NIGHT_MODE.valueCompat) ".Black" else ""
        return resources.getIdentifier(customThemeName, null, null)
    }

    // The themes already use the system's dynamic colours, so there is nothing to do for those.
    private fun applyAccentColor(activity: Activity, accentColor: String) {
        val color = AccentColor.parse(accentColor) ?: return
        val options = DynamicColorsOptions.Builder()
            .setContentBasedSource(color)
            .setOnAppliedCallback {
                // The palette replaces the surface colours, including the black ones.
                if (Settings.BLACK_NIGHT_MODE.valueCompat) {
                    it.theme.applyStyle(R.style.ThemeOverlay_MaterialFiles_Black, true)
                }
            }
            .build()
        DynamicColors.applyToActivityIfAvailable(activity, options)
    }

    // The colours that Material generates are replaced by the ones the user picked, if any. Text
    // that has no colour of its own is the primary text colour faded towards the surface.
    private fun applyCustomColors(activity: Activity) {
        val night = NightModeHelper.isInNightMode(activity as AppCompatActivity)
        // Black night mode wins over a custom dark background.
        val keepBlack = night && Settings.BLACK_NIGHT_MODE.valueCompat
        val custom = CustomColors.Role.entries.associateWith { CustomColors.get(it, night) }
        val surface = custom[CustomColors.Role.BACKGROUND]?.takeIf { !keepBlack }
            ?: MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorSurface, Color.BLACK
            )
        val text = custom[CustomColors.Role.TEXT]
            ?: MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, Color.GRAY
            )
        val secondary = custom[CustomColors.Role.SECONDARY_TEXT]
            ?: ColorUtils.blendARGB(text, surface, SECONDARY_TEXT_FADE)
        val overrides = mutableMapOf<Int, Int>()
        fun put(names: List<String>, color: Int) {
            for (name in names) {
                for (id in colorIds(activity, name, night)) {
                    overrides[id] = color
                }
            }
        }
        for ((role, color) in custom) {
            if (color == null || role == CustomColors.Role.SECONDARY_TEXT
                || (role == CustomColors.Role.BACKGROUND && keepBlack)) {
                continue
            }
            put(role.names, color)
            put(role.onNames, CustomColors.readableOn(color))
        }
        put(CustomColors.Role.SECONDARY_TEXT.names, secondary)
        custom[CustomColors.Role.FOLDER]?.let {
            overrides[R.color.folder_color_custom] = it
            activity.theme.applyStyle(R.style.ThemeOverlay_MaterialFiles_FolderColor, true)
        }
        ColorResourcesOverride.getInstance()?.applyIfPossible(activity, overrides)
    }

    private fun colorIds(activity: Activity, name: String, night: Boolean): List<Int> {
        val resources = activity.resources
        // Material's colours live in this app's resource package.
        val packageName = resources.getResourcePackageName(R.color.material_red)
        val dynamicPrefix = "m3_sys_color_dynamic_${if (night) "dark" else "light"}_"
        return listOf("material_personalized_color_$name", "$dynamicPrefix$name").mapNotNull {
            resources.getIdentifier(it, "color", packageName).takeIf { id -> id != 0 }
        }
    }

    /** How far secondary text is faded from the primary text colour towards the surface. */
    private const val SECONDARY_TEXT_FADE = 0.25f

    private fun isBlackThemeChange(
        @StyleRes themeRes1: Int,
        @StyleRes themeRes2: Int,
        context: Context
    ): Boolean {
        val resources = context.resources
        val themeName1 = resources.getResourceName(themeRes1)
        val themeName2 = resources.getResourceName(themeRes2)
        return themeName1 == "$themeName2.Black" || themeName2 == "$themeName1.Black"
    }

    private class ActivityTheme(
        @StyleRes val baseThemeRes: Int,
        val accentColor: String,
        val customColors: String
    )

    interface OnThemeChangedListener {
        fun onThemeChanged(@StyleRes theme: Int)
    }
}
