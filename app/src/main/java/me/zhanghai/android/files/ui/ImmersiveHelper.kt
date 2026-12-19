/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.app.Activity
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Hides and shows the system bars with the content laid out behind them; the bars come back
 * temporarily on a swipe from the edge. Replaces the SystemUiHelper library.
 *
 * @param insetsView a view that receives the window insets, to find out when the bars appear or go
 * @param onVisibilityChanged called with whether the system bars are visible
 */
class ImmersiveHelper(
    activity: Activity,
    insetsView: View,
    private val onVisibilityChanged: (Boolean) -> Unit
) {
    private val window = activity.window
    private val controller = WindowInsetsControllerCompat(window, window.decorView)

    var isVisible = true
        private set

    init {
        // The content goes behind the bars, as the bars come and go.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ViewCompat.setOnApplyWindowInsetsListener(insetsView) { view, insets ->
            val visible = insets.isVisible(WindowInsetsCompat.Type.systemBars())
            if (visible != isVisible) {
                isVisible = visible
                onVisibilityChanged(visible)
            }
            // Not consumed, and passed on as the view would have done without a listener.
            ViewCompat.onApplyWindowInsets(view, insets)
        }
    }

    fun show() {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }

    fun hide() {
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    fun toggle() {
        if (isVisible) hide() else show()
    }
}
