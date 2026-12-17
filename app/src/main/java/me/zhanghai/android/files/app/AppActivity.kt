/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.app

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.theme.custom.CustomThemeHelper
import me.zhanghai.android.files.theme.night.NightModeHelper
import me.zhanghai.android.files.util.valueCompat

abstract class AppActivity : AppCompatActivity() {
    private var isDelegateCreated = false

    private lateinit var appliedTextSize: String

    private lateinit var appliedFont: String

    // The text size scales the font scale this activity starts with.
    override fun attachBaseContext(newBase: Context) {
        appliedTextSize = Settings.TEXT_SIZE.valueCompat
        appliedFont = Settings.FONT.valueCompat
        val percent = appliedTextSize.toIntOrNull()?.takeIf { it > 0 } ?: 100
        super.attachBaseContext(
            if (percent == 100) {
                newBase
            } else {
                val configuration = Configuration(newBase.resources.configuration)
                    .apply { fontScale *= percent / 100f }
                newBase.createConfigurationContext(configuration)
            }
        )
    }

    override fun getDelegate(): AppCompatDelegate {
        val delegate = super.getDelegate()

        if (!isDelegateCreated) {
            isDelegateCreated = true
            NightModeHelper.apply(this)
        }
        return delegate
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CustomThemeHelper.apply(this)

        super.onCreate(savedInstanceState)

        // Also reached when coming back to an activity after changing the settings.
        Settings.TEXT_SIZE.observe(this) { if (it != appliedTextSize) recreate() }
        Settings.FONT.observe(this) { if (it != appliedFont) recreate() }
    }

    override fun onSupportNavigateUp(): Boolean {
        if (!super.onSupportNavigateUp()) {
            finish()
        }
        return true
    }
}
