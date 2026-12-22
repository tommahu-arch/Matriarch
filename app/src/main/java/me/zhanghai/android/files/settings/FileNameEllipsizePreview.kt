/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.text.TextUtils
import android.util.AttributeSet
import android.widget.LinearLayout
import android.widget.TextView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.valueCompat

/** Sample long file names, cut the way the file list will cut them (the space is narrower than a name). */
class FileNameEllipsizePreview @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {
    private val names = listOf(
        "Quarterly_report_final_version_2026-12-22_signed.pdf",
        "IMG_20261222_184933_0017_edited_for_printing.jpg",
        "backup-of-the-whole-phone-before-the-big-update.tar.xz"
    )
    private val views: List<TextView>

    init {
        orientation = VERTICAL
        val density = resources.displayMetrics.density
        views = names.map { name ->
            TextView(context).apply {
                text = name
                setSingleLine(true)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
                setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
                marqueeRepeatLimit = -1
            }.also { addView(it, LayoutParams((SAMPLE_WIDTH_DP * density).toInt(), LayoutParams.WRAP_CONTENT)) }
        }
        // Names that fit would show nothing, and a tablet is wide: the samples have a fixed width.
        update()
    }

    fun update() {
        val ellipsize = Settings.FILE_NAME_ELLIPSIZE.valueCompat
        for (view in views) {
            view.ellipsize = ellipsize
            view.isSelected = ellipsize == TextUtils.TruncateAt.MARQUEE
            view.requestLayout()
        }
    }

    private companion object {
        const val SAMPLE_WIDTH_DP = 240
    }
}
