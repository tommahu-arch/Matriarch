/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.RelativeCornerSize
import com.google.android.material.shape.ShapeAppearanceModel
import me.zhanghai.android.files.R
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.theme.custom.CustomColors
import me.zhanghai.android.files.util.dpToDimensionPixelSize
import me.zhanghai.android.files.util.getColorByAttr
import me.zhanghai.android.files.util.valueCompat

/** Shape, size and color of the [+] button of the file list (Settings > Add button). */
object AddButtonStyle {
    /** Values of [Settings.ADD_BUTTON_SHAPE]. */
    private val shapes = mapOf(
        "circle" to Pair(CornerFamily.ROUNDED, 0.5f),
        "rounded" to Pair(CornerFamily.ROUNDED, 0.3f),
        "soft" to Pair(CornerFamily.ROUNDED, 0.14f),
        "cut" to Pair(CornerFamily.CUT, 0.25f)
    )

    /** Shape, size, color and position. */
    fun apply(button: FloatingActionButton) {
        applyLook(button)
        applyPosition(button)
    }

    /** Shape, size and color only (the position screen places the button itself). */
    fun applyLook(button: FloatingActionButton) {
        val context = button.context
        val (family, size) = shapes[Settings.ADD_BUTTON_SHAPE.valueCompat] ?: shapes.getValue("circle")
        button.shapeAppearanceModel = ShapeAppearanceModel.builder()
            .setAllCorners(family, 0f)
            .setAllCornerSizes(RelativeCornerSize(size))
            .build()
        val sizeDp = Settings.ADD_BUTTON_SIZE.valueCompat.toIntOrNull()?.coerceIn(32, 128) ?: 56
        button.customSize = context.dpToDimensionPixelSize(sizeDp)
        // The icon grows with the button (24 dp in the standard 56 dp one).
        button.setMaxImageSize(context.dpToDimensionPixelSize(sizeDp * 24 / 56))
        val custom = CustomColors.get(CustomColors.Role.ADD_BUTTON, CustomColors.isNight(context))
        val background = custom
            ?: context.getColorByAttr(com.google.android.material.R.attr.colorSecondaryContainer)
        val icon = if (custom != null) {
            CustomColors.readableOn(custom)
        } else {
            context.getColorByAttr(com.google.android.material.R.attr.colorOnSecondaryContainer)
        }
        button.backgroundTintList = ColorStateList.valueOf(background)
        button.imageTintList = ColorStateList.valueOf(icon)
    }

    /** The corner of the file list a position is measured from. */
    enum class Corner(val id: String, val isRight: Boolean, val isBottom: Boolean) {
        TOP_LEFT("tl", false, false),
        TOP_RIGHT("tr", true, false),
        BOTTOM_LEFT("bl", false, true),
        BOTTOM_RIGHT("br", true, true)
    }

    /**
     * The button's distance from [corner], in dp: [dx] from the left or right edge and [dy] from
     * the top or bottom edge, whichever the corner is on.
     */
    data class Position(val corner: Corner, val dx: Int, val dy: Int) {
        /** The value saved in [Settings.ADD_BUTTON_POSITION]. */
        fun format(): String = if (this == DEFAULT) "default" else "${corner.id},$dx,$dy"

        companion object {
            val DEFAULT = Position(Corner.BOTTOM_RIGHT, 16, 16)

            /** The position saved as [value], the default one for "default" or anything else. */
            fun parse(value: String): Position {
                val parts = value.split(',')
                if (parts.size != 3) {
                    return DEFAULT
                }
                val corner = Corner.entries.firstOrNull { it.id == parts[0].trim() } ?: return DEFAULT
                val dx = parts[1].trim().toIntOrNull() ?: return DEFAULT
                val dy = parts[2].trim().toIntOrNull() ?: return DEFAULT
                return Position(corner, dx.coerceAtLeast(0), dy.coerceAtLeast(0))
            }
        }
    }

    fun position(): Position = Position.parse(Settings.ADD_BUTTON_POSITION.valueCompat)

    /** Where the button was when [hold] was called, relative to the container's padding. */
    private class Hold(val width: Int, val left: Int, val top: Int)

    /**
     * Pins [button] to where it is on screen until [release]. The dialog the button opens brings
     * up the keyboard, which takes room from the bottom of the file list (as padding or as height),
     * and a button placed from the bottom or by fractions would follow it up.
     */
    fun hold(button: View) {
        val container = button.parent as? ViewGroup ?: return
        container.setTag(
            R.id.add_button_hold_tag,
            Hold(
                container.width, button.left - container.paddingLeft,
                button.top - container.paddingTop
            )
        )
        applyPosition(button)
    }

    /** Ends [hold]: the button goes back to its saved position. */
    fun release(button: View) {
        val container = button.parent as? ViewGroup ?: return
        container.setTag(R.id.add_button_hold_tag, null)
        applyPosition(button)
    }

    /**
     * Puts [button] (a child of a [FrameLayout]) at the saved position, and keeps it there when the
     * container changes size (rotation, split view).
     */
    fun applyPosition(button: View) {
        val container = button.parent as? ViewGroup ?: return
        val update = {
            val params = button.layoutParams as FrameLayout.LayoutParams
            val density = button.resources.displayMetrics.density
            var hold = container.getTag(R.id.add_button_hold_tag) as? Hold
            if (hold != null && container.width != hold.width) {
                // Rotated or resized: where the button was no longer means anything.
                container.setTag(R.id.add_button_hold_tag, null)
                hold = null
            }
            val gravity: Int
            var left = 0
            var top = 0
            var right = 0
            var bottom = 0
            if (hold != null) {
                gravity = Gravity.TOP or Gravity.START
                left = hold.left
                top = hold.top
            } else {
                val position = position()
                // A pane too small for the distance still shows the button, at its far edge.
                val maxDx = if (button.width > 0) {
                    container.width - container.paddingLeft - container.paddingRight - button.width
                } else {
                    Int.MAX_VALUE
                }
                val maxDy = if (button.height > 0) {
                    container.height - container.paddingTop - container.paddingBottom - button.height
                } else {
                    Int.MAX_VALUE
                }
                val dx = Math.round(position.dx * density).coerceIn(0, maxDx.coerceAtLeast(0))
                val dy = Math.round(position.dy * density).coerceIn(0, maxDy.coerceAtLeast(0))
                gravity = (if (position.corner.isRight) Gravity.END else Gravity.START) or
                    (if (position.corner.isBottom) Gravity.BOTTOM else Gravity.TOP)
                if (position.corner.isRight) right = dx else left = dx
                if (position.corner.isBottom) bottom = dy else top = dy
            }
            // Only when something changed, as a new layout would run this again.
            if (params.gravity != gravity || params.leftMargin != left || params.topMargin != top ||
                params.rightMargin != right || params.bottomMargin != bottom) {
                params.gravity = gravity
                params.setMargins(left, top, right, bottom)
                button.layoutParams = params
            }
        }
        update()
        // Both the container and the button change size; the margins depend on both.
        // Also when only the padding changed (the keyboard going away gives the room back as
        // padding); update() does nothing if the margins are already right.
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            container.post(update)
        }
        (container.getTag(R.id.add_button_layout_listener_tag) as? View.OnLayoutChangeListener)
            ?.let { container.removeOnLayoutChangeListener(it); button.removeOnLayoutChangeListener(it) }
        container.setTag(R.id.add_button_layout_listener_tag, listener)
        container.addOnLayoutChangeListener(listener)
        button.addOnLayoutChangeListener(listener)
    }
}
