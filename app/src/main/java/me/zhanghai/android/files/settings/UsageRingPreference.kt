/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.util.AttributeSet
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.valueCompat

/** The usage ring row of the settings: a switch, and the screen with the levels and colors. */
class UsageRingPreference(context: Context, attrs: AttributeSet?) :
    SwitchScreenPreference(context, attrs) {
    override val enabledSetting: SettingLiveData<Boolean>
        get() = Settings.DRAWER_USAGE_RING

    override val screenActivity: Class<*>
        get() = UsageRingActivity::class.java

    override fun getSummary(): CharSequence {
        if (!Settings.DRAWER_USAGE_RING.valueCompat) {
            return context.getString(R.string.settings_drawer_usage_ring_summary)
        }
        return context.getString(
            R.string.settings_drawer_usage_summary_format,
            Settings.DRAWER_USAGE_WARNING_PERCENT.valueCompat,
            Settings.DRAWER_USAGE_CRITICAL_PERCENT.valueCompat
        )
    }
}
