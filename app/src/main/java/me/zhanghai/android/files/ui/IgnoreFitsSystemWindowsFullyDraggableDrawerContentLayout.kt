/*
 * Copyright (c) 2021 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.content.Context
import android.util.AttributeSet
import android.view.WindowInsets
import androidx.annotation.AttrRes
import android.widget.FrameLayout

/**
 * The drawer's content container. It used to let the drawer be dragged from anywhere (drakeet's
 * FullDraggableContainer, which reached into DrawerLayout by reflection); now only the edge swipe
 * and the burger button open the drawer. The class keeps its name to keep upstream merges clean.
 */
class IgnoreFitsSystemWindowsFullyDraggableDrawerContentLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, @AttrRes defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {
    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets = insets
}
