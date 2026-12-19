/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.google.android.material.floatingactionbutton.FloatingActionButton
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.AddButtonPositionActivityBinding
import me.zhanghai.android.files.ui.AddButtonStyle
import me.zhanghai.android.files.util.dpToDimensionPixelSize
import me.zhanghai.android.files.util.getColorByAttr


/**
 * A stand-in for the file list where the [+] button can be dragged to where the user wants it, or
 * typed in: a corner of the list and the distance from it in dp. Everything is saved at once;
 * "Reset position" brings the default (bottom right, 16 dp and 16 dp) back.
 */
class AddButtonPositionActivity : AppActivity() {
    private lateinit var binding: AddButtonPositionActivityBinding

    private val button: FloatingActionButton
        get() = binding.previewButton

    private var position = AddButtonStyle.Position.DEFAULT

    /** Whether the boxes are being filled in by us, not typed into. */
    private var isUpdatingViews = false

    private val density: Float
        get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Calls ensureSubDecor().
        findViewById<View>(android.R.id.content)
        binding = AddButtonPositionActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)

        fillMockList()
        AddButtonStyle.applyLook(button)
        position = AddButtonStyle.position()
        binding.previewArea.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or2, ob ->
            if (r - l != or2 - ol || b - t != ob - ot) {
                binding.previewArea.post { render() }
            }
        }
        button.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or2, ob ->
            if (r - l != or2 - ol || b - t != ob - ot) {
                binding.previewArea.post { render() }
            }
        }
        setUpDragging()
        setUpControls()
        binding.resetButton.setOnClickListener { change(AddButtonStyle.Position.DEFAULT) }
    }

    private fun roomX() = (binding.previewArea.width - button.width).coerceAtLeast(0)

    private fun roomY() = (binding.previewArea.height - button.height).coerceAtLeast(0)

    private fun maxDx() = (roomX() / density).toInt()

    private fun maxDy() = (roomY() / density).toInt()

    /** The button's left edge in the preview for [position], in pixels. */
    private fun leftOf(position: AddButtonStyle.Position): Int =
        if (position.corner.isRight) {
            roomX() - Math.round(position.dx * density)
        } else {
            Math.round(position.dx * density)
        }.coerceIn(0, roomX())

    private fun topOf(position: AddButtonStyle.Position): Int =
        if (position.corner.isBottom) {
            roomY() - Math.round(position.dy * density)
        } else {
            Math.round(position.dy * density)
        }.coerceIn(0, roomY())

    /** The position of a button at ([left], [top]) pixels, measured from the nearest corner. */
    private fun positionAt(left: Int, top: Int): AddButtonStyle.Position {
        val isRight = left + button.width / 2 > binding.previewArea.width / 2
        val isBottom = top + button.height / 2 > binding.previewArea.height / 2
        val corner = AddButtonStyle.Corner.entries.first {
            it.isRight == isRight && it.isBottom == isBottom
        }
        val dx = Math.round((if (isRight) roomX() - left else left) / density)
        val dy = Math.round((if (isBottom) roomY() - top else top) / density)
        return AddButtonStyle.Position(corner, dx.coerceIn(0, maxDx()), dy.coerceIn(0, maxDy()))
    }

    /** Sets, shows and saves a new position. */
    private fun change(newPosition: AddButtonStyle.Position) {
        position = AddButtonStyle.Position(
            newPosition.corner, newPosition.dx.coerceIn(0, maxDx()),
            newPosition.dy.coerceIn(0, maxDy())
        )
        Settings.ADD_BUTTON_POSITION.putValue(position.format())
        render()
    }

    /** Puts the button, the chips and the boxes in line with [position]. */
    private fun render() {
        if (binding.previewArea.width == 0 || button.width == 0) {
            return
        }
        moveTo(leftOf(position), topOf(position))
        showPosition()
    }

    private fun showPosition() {
        isUpdatingViews = true
        binding.anchorGroup.check(
            when (position.corner) {
                AddButtonStyle.Corner.TOP_LEFT -> R.id.anchorTopLeft
                AddButtonStyle.Corner.TOP_RIGHT -> R.id.anchorTopRight
                AddButtonStyle.Corner.BOTTOM_LEFT -> R.id.anchorBottomLeft
                AddButtonStyle.Corner.BOTTOM_RIGHT -> R.id.anchorBottomRight
            }
        )
        binding.dxLayout.hint = getString(
            if (position.corner.isRight) R.string.settings_add_button_from_right
            else R.string.settings_add_button_from_left
        )
        binding.dyLayout.hint = getString(
            if (position.corner.isBottom) R.string.settings_add_button_from_bottom
            else R.string.settings_add_button_from_top
        )
        setText(binding.dxEdit, position.dx)
        setText(binding.dyEdit, position.dy)
        isUpdatingViews = false
    }

    private fun setText(edit: EditText, value: Int) {
        // Not while the user types in it.
        if (!edit.hasFocus() || edit.text.toString().toIntOrNull() != value) {
            edit.setText(value.toString())
            edit.setSelection(edit.text.length)
        }
    }

    private fun setUpControls() {
        binding.anchorGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isUpdatingViews || checkedIds.isEmpty()) {
                return@setOnCheckedStateChangeListener
            }
            val corner = when (checkedIds.first()) {
                R.id.anchorTopLeft -> AddButtonStyle.Corner.TOP_LEFT
                R.id.anchorTopRight -> AddButtonStyle.Corner.TOP_RIGHT
                R.id.anchorBottomLeft -> AddButtonStyle.Corner.BOTTOM_LEFT
                else -> AddButtonStyle.Corner.BOTTOM_RIGHT
            }
            if (corner == position.corner) {
                return@setOnCheckedStateChangeListener
            }
            // The button stays where it is; only what the distances are measured from changes.
            val left = leftOf(position)
            val top = topOf(position)
            val dx = Math.round((if (corner.isRight) roomX() - left else left) / density)
            val dy = Math.round((if (corner.isBottom) roomY() - top else top) / density)
            change(AddButtonStyle.Position(corner, dx, dy))
        }
        fun commit(edit: EditText, isX: Boolean) {
            if (isUpdatingViews) {
                return
            }
            val value = edit.text.toString().toIntOrNull() ?: return
            change(
                if (isX) position.copy(dx = value) else position.copy(dy = value)
            )
        }
        binding.dxEdit.doAfterTextChanged { commit(binding.dxEdit, true) }
        binding.dyEdit.doAfterTextChanged { commit(binding.dyEdit, false) }
        binding.dxEdit.setOnEditorActionListener { view, _, _ -> done(view) }
        binding.dyEdit.setOnEditorActionListener { view, _, _ -> done(view) }
        binding.dxMinus.setOnClickListener { change(position.copy(dx = position.dx - 1)) }
        binding.dxPlus.setOnClickListener { change(position.copy(dx = position.dx + 1)) }
        binding.dyMinus.setOnClickListener { change(position.copy(dy = position.dy - 1)) }
        binding.dyPlus.setOnClickListener { change(position.copy(dy = position.dy + 1)) }
    }

    private fun done(view: View): Boolean {
        view.clearFocus()
        getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(view.windowToken, 0)
        // Shows what was kept after limiting the value.
        render()
        return true
    }

    /** A header and grey placeholder rows, so that it is clear what the button floats over. */
    private fun fillMockList() {
        val color = getColorByAttr(com.google.android.material.R.attr.colorOutlineVariant)
        // What is above the list in the file list (toolbar, tabs, path bar), as the button's area
        // starts at the top of all of it.
        binding.mockList.addView(
            View(this).apply {
                setBackgroundColor(
                    getColorByAttr(com.google.android.material.R.attr.colorSurfaceContainer)
                )
            },
            LinearLayout.LayoutParams(-1, dpToDimensionPixelSize(52 + 36 + 36))
        )
        val rowHeight = dpToDimensionPixelSize(56)
        val iconSize = dpToDimensionPixelSize(40)
        val bar = dpToDimensionPixelSize(10)
        repeat(24) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpToDimensionPixelSize(16), 0, dpToDimensionPixelSize(16), 0)
            }
            row.addView(
                View(this).apply {
                    background = GradientDrawable().apply {
                        setColor(color)
                        cornerRadius = dpToDimensionPixelSize(6).toFloat()
                    }
                },
                LinearLayout.LayoutParams(iconSize, iconSize)
            )
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpToDimensionPixelSize(16), 0, 0, 0)
            }
            fun line(widthDp: Int) = View(this).apply {
                background = GradientDrawable().apply {
                    setColor(color)
                    cornerRadius = bar.toFloat()
                }
            }.also {
                texts.addView(
                    it,
                    LinearLayout.LayoutParams(dpToDimensionPixelSize(widthDp), bar).apply {
                        topMargin = dpToDimensionPixelSize(3)
                        bottomMargin = dpToDimensionPixelSize(3)
                    }
                )
            }
            line(150 + (it * 37) % 90)
            line(80)
            row.addView(texts)
            binding.mockList.addView(row, LinearLayout.LayoutParams(-1, rowHeight))
        }
    }

    private fun moveTo(left: Int, top: Int) {
        val params = button.layoutParams as FrameLayout.LayoutParams
        params.gravity = Gravity.TOP or Gravity.START
        params.setMargins(left.coerceIn(0, roomX()), top.coerceIn(0, roomY()), 0, 0)
        button.layoutParams = params
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setUpDragging() {
        var downX = 0f
        var downY = 0f
        var startLeft = 0
        var startTop = 0
        button.setOnTouchListener { _, event ->
            val params = button.layoutParams as FrameLayout.LayoutParams
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startLeft = params.leftMargin
                    startTop = params.topMargin
                    binding.dxEdit.clearFocus()
                    binding.dyEdit.clearFocus()
                    button.parent.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val left = (startLeft + (event.rawX - downX).toInt()).coerceIn(0, roomX())
                    val top = (startTop + (event.rawY - downY).toInt()).coerceIn(0, roomY())
                    moveTo(left, top)
                    // The boxes follow the finger, measured from the nearest corner.
                    position = positionAt(left, top)
                    showPosition()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // Settles on the whole dp the boxes show, and saves.
                    change(position)
                    true
                }
                else -> false
            }
        }
    }
}
