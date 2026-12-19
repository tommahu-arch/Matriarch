/*
 * Copyright (c) 2020 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.compat

import android.content.res.ColorStateList
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.view.View
import androidx.annotation.IdRes
import androidx.core.view.ViewCompat

@Suppress("UNCHECKED_CAST")
fun <T : View> View.requireViewByIdCompat(@IdRes id: Int): T =
    ViewCompat.requireViewById(this, id) as T

var View.scrollIndicatorsCompat: Int
    get() = ViewCompat.getScrollIndicators(this)
    set(value) {
        ViewCompat.setScrollIndicators(this, value)
    }

fun View.setScrollIndicatorsCompat(indicators: Int, mask: Int) {
    ViewCompat.setScrollIndicators(this, indicators, mask)
}

// Views have had a foreground since API 23 (before that this used the ForegroundCompat library).
var View.foregroundCompat: Drawable?
    get() = foreground
    set(value) {
        foreground = value
    }

var View.foregroundGravityCompat: Int
    get() = foregroundGravity
    set(value) {
        foregroundGravity = value
    }

var View.foregroundTintListCompat: ColorStateList?
    get() = foregroundTintList
    set(value) {
        foregroundTintList = value
    }

var View.foregroundTintModeCompat: PorterDuff.Mode?
    get() = foregroundTintMode
    set(value) {
        foregroundTintMode = value
    }
