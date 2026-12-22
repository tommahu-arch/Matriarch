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
 * A whole number kept as a string: a slider from [sliderMin] to [sliderMax], and a field where anything
 * from [sliderMin] to [typedMax] can be typed. Both change the setting at once, so previews follow.
 */
abstract class SliderValuePreference(context: Context, attrs: AttributeSet?) :
    Preference(context, attrs) {
    protected abstract val sliderMin: Int
    protected abstract val sliderMax: Int
    protected abstract val typedMax: Int

    private var value = 0

    init {
        layoutResource = R.layout.grid_width_preference
        isSelectable = false
    }

    override fun onGetDefaultValue(a: TypedArray, index: Int): Any? = a.getString(index)

    override fun onSetInitialValue(defaultValue: Any?) {
        value = (getPersistedString(defaultValue as String?)?.toIntOrNull() ?: sliderMin)
            .coerceIn(sliderMin, typedMax)
    }

    private fun setNumber(number: Int) {
        if (number == value) {
            return
        }
        value = number
        persistString(number.toString())
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        val slider = holder.findViewById(R.id.widthSlider) as Slider
        val edit = holder.findViewById(R.id.widthEdit) as EditText
        slider.clearOnChangeListeners()
        slider.valueFrom = sliderMin.toFloat()
        slider.valueTo = sliderMax.toFloat()
        slider.stepSize = 1f
        // A tick for each of a hundred steps would only make a dotted track.
        slider.isTickVisible = sliderMax - sliderMin <= 10
        slider.value = value.coerceIn(sliderMin, sliderMax).toFloat()
        edit.filters = arrayOf(android.text.InputFilter.LengthFilter(typedMax.toString().length))
        edit.setText(value.toString())

        slider.addOnChangeListener { _, sliderValue, fromUser ->
            if (fromUser) {
                setNumber(sliderValue.toInt())
                edit.setText(sliderValue.toInt().toString())
            }
        }
        // A valid number applies while typing; the field is put right when it is left.
        edit.doAfterTextChanged { text ->
            val typed = text?.toString()?.toIntOrNull() ?: return@doAfterTextChanged
            if (typed in sliderMin..typedMax) {
                setNumber(typed)
                slider.value = typed.coerceIn(sliderMin, sliderMax).toFloat()
            }
        }
        val settle = {
            val typed = edit.text.toString().toIntOrNull()
            if (typed == null || typed !in sliderMin..typedMax) {
                Toast.makeText(
                    context,
                    context.getString(R.string.settings_slider_range_format, sliderMin, typedMax),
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

/** The thickness of the grid lines in pixels: a slider for 1 to 5, and typed values up to 20. */
class GridWidthPreference(context: Context, attrs: AttributeSet?) :
    SliderValuePreference(context, attrs) {
    override val sliderMin = 1
    override val sliderMax = 5
    override val typedMax = GridLines.MAX_WIDTH
}

/** A percentage of the space used, 1 to 100, for the usage ring's warning and critical levels. */
class UsagePercentPreference(context: Context, attrs: AttributeSet?) :
    SliderValuePreference(context, attrs) {
    override val sliderMin = 1
    override val sliderMax = 100
    override val typedMax = 100
}
