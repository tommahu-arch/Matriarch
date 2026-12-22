/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.content.Intent
import android.util.AttributeSet
import androidx.preference.Preference
import me.zhanghai.android.files.ui.FontCatalog
import me.zhanghai.android.files.util.valueCompat

/** The settings row for the font: shows the chosen font, opens the screen with the preview. */
class FontPreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {
    init {
        isPersistent = false
    }

    /** Redraws the row, after the font was changed on its own screen. */
    fun refresh() = notifyChanged()

    override fun getSummary(): CharSequence {
        val id = Settings.FONT.valueCompat
        return FontCatalog.entries.firstOrNull { it.id == id }?.label
            ?: FontCatalog.entries.first().label
    }

    override fun onClick() {
        context.startActivity(Intent(context, FontActivity::class.java))
    }
}
