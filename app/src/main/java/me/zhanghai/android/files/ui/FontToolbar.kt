/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.Toolbar

/** A toolbar whose title and subtitle use the font chosen in the settings. */
class FontToolbar(context: Context, attrs: AttributeSet?) : Toolbar(context, attrs) {
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        // The title views are created by the toolbar itself, not inflated.
        FontHelper.applyToChildren(this)

        super.onLayout(changed, l, t, r, b)
    }
}
