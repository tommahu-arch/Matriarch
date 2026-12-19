/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.util

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach

/**
 * Adds the system bars and display cutout insets to this view's padding, on the chosen sides, on
 * top of the padding it has now. The insets are not consumed. Replaces the Insetter library.
 */
fun View.applySystemWindowInsetsToPadding(
    left: Boolean = false,
    top: Boolean = false,
    right: Boolean = false,
    bottom: Boolean = false
) {
    val initialLeft = paddingLeft
    val initialTop = paddingTop
    val initialRight = paddingRight
    val initialBottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val systemWindowInsets = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        view.setPadding(
            initialLeft + if (left) systemWindowInsets.left else 0,
            initialTop + if (top) systemWindowInsets.top else 0,
            initialRight + if (right) systemWindowInsets.right else 0,
            initialBottom + if (bottom) systemWindowInsets.bottom else 0
        )
        insets
    }
    doOnAttach { it.requestApplyInsets() }
}
