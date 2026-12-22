/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.content.Intent
import android.util.AttributeSet
import androidx.preference.Preference
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.valueCompat

/** The settings row for long file names: shows the current choice, opens the screen with the preview. */
class FileNameEllipsizePreference(context: Context, attrs: AttributeSet?) :
    Preference(context, attrs) {
    init {
        isPersistent = false
    }

    /** Redraws the row, after the choice was changed on its own screen. */
    fun refresh() = notifyChanged()

    override fun getSummary(): CharSequence =
        context.resources.getStringArray(R.array.settings_file_name_ellipsize_entries)[
            Settings.FILE_NAME_ELLIPSIZE.valueCompat.ordinal
        ]

    override fun onClick() {
        context.startActivity(Intent(context, FileNameEllipsizeActivity::class.java))
    }
}
