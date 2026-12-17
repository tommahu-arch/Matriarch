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
        activityThemes[activity] = ActivityTheme(baseThemeRes, accentColor)
        val customThemeRes = getCustomThemeRes(baseThemeRes, activity)
        activity.setThemeCompat(customThemeRes)
        applyAccentColor(activity, accentColor)
        applySecondaryTextColor(activity)
    }

    fun sync() {
        for ((activity, theme) in activityThemes) {
            val currentThemeRes = activity.themeResIdCompat
            val customThemeRes = getCustomThemeRes(theme.baseThemeRes, activity)
            val isAccentColorChanged = theme.accentColor != Settings.ACCENT_COLOR.valueCompat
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

    // Secondary text (dates and the like) is the primary text colour faded towards the surface, so
    // that it is less visible than the file name in the light and the dark theme alike.
    private fun applySecondaryTextColor(activity: Activity) {
        val onSurface = MaterialColors.getColor(
            activity, com.google.android.material.R.attr.colorOnSurface, Color.GRAY
        )
        val surface = MaterialColors.getColor(
            activity, com.google.android.material.R.attr.colorSurface, Color.BLACK
        )
        val secondary = ColorUtils.blendARGB(onSurface, surface, SECONDARY_TEXT_FADE)
        ColorResourcesOverride.getInstance()?.applyIfPossible(
            activity,
            mapOf(
                com.google.android.material.R.color.material_personalized_color_on_surface_variant to
                    secondary,
                com.google.android.material.R.color.m3_sys_color_dynamic_dark_on_surface_variant to
                    secondary,
                com.google.android.material.R.color.m3_sys_color_dynamic_light_on_surface_variant to
                    secondary
            )
        )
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

    private class ActivityTheme(@StyleRes val baseThemeRes: Int, val accentColor: String)

    interface OnThemeChangedListener {
        fun onThemeChanged(@StyleRes theme: Int)
    }
}
