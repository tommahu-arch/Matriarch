/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.util.AttributeSet
import android.view.WindowInsets
import android.widget.FrameLayout
import me.zhanghai.android.files.theme.custom.CustomColors
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import com.google.android.material.shape.MaterialShapeDrawable

class NavigationFrameLayout : FrameLayout {
    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context, attrs: AttributeSet?, @AttrRes defStyleAttr: Int) : super(
        context, attrs, defStyleAttr
    )

    constructor(
        context: Context,
        attrs: AttributeSet?,
        @AttrRes defStyleAttr: Int,
        @StyleRes defStyleRes: Int
    ) : super(context, attrs, defStyleAttr, defStyleRes)

    init {
        val background = background
        val custom = CustomColors.get(CustomColors.Role.PANELS, CustomColors.isNight(context))
        if (custom != null) {
            // A colour the user picked is used as it is, without the elevation tint.
            this.background = ColorDrawable(custom)
        } else if (background is ColorDrawable) {
            this.background = MaterialShapeDrawable().apply {
                fillColor = ColorStateList.valueOf(background.color)
                initializeElevationOverlay(context)
                // A fixed elevation, so that the tint of the panel is the same whether it floats
                // above the content (portrait) or sits beside it (landscape).
                elevation = TINT_ELEVATION_DP * resources.displayMetrics.density
            }
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets = insets

    private companion object {
        private const val TINT_ELEVATION_DP = 10f
    }
}
