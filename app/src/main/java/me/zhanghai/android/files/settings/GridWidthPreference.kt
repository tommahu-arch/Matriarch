/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.content.res.TypedArray
import android.util.AttributeSet
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.slider.Slider
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filelist.GridLines

/**
 * The thickness of the grid lines in pixels: a slider for 1 to 5, and a field where up to
 * [GridLines.MAX_WIDTH] can be typed. Both change the setting at once, so the preview follows.
 */
class GridWidthPreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {
    private var value = 1

    init {
        layoutResource = R.layout.grid_width_preference
        isSelectable = false
    }

    override fun onGetDefaultValue(a: TypedArray, index: Int): Any? = a.getString(index)

    override fun onSetInitialValue(defaultValue: Any?) {
        value = (getPersistedString(defaultValue as String?)?.toIntOrNull() ?: 1)
            .coerceIn(1, GridLines.MAX_WIDTH)
    }

    private fun setWidth(width: Int) {
        if (width == value) {
            return
        }
        value = width
        persistString(width.toString())
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        val slider = holder.findViewById(R.id.widthSlider) as Slider
        val edit = holder.findViewById(R.id.widthEdit) as EditText
        slider.clearOnChangeListeners()
        slider.value = value.coerceIn(1, 5).toFloat()
        edit.setText(value.toString())

        slider.addOnChangeListener { _, sliderValue, fromUser ->
            if (fromUser) {
                setWidth(sliderValue.toInt())
                edit.setText(sliderValue.toInt().toString())
            }
        }
        // A valid number applies while typing; the field is put right when it is left.
        edit.doAfterTextChanged { text ->
            val typed = text?.toString()?.toIntOrNull() ?: return@doAfterTextChanged
            if (typed in 1..GridLines.MAX_WIDTH) {
                setWidth(typed)
                slider.value = typed.coerceIn(1, 5).toFloat()
            }
        }
        val settle = {
            val typed = edit.text.toString().toIntOrNull()
            if (typed == null || typed !in 1..GridLines.MAX_WIDTH) {
                Toast.makeText(
                    context,
                    context.getString(R.string.settings_grid_width_range_format, GridLines.MAX_WIDTH),
                    Toast.LENGTH_SHORT
                ).show()
                edit.setText(value.toString())
            }
        }
        edit.setOnEditorActionListener { view, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                settle()
                view.clearFocus()
                true
            } else {
                false
            }
        }
        edit.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                settle()
            }
        }
    }
}
