package me.zhanghai.android.files.theme.custom

import android.content.Context
import android.content.res.TypedArray
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import androidx.core.view.isVisible
import androidx.preference.DialogPreference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.color.DynamicColors
import com.takisoft.preferencex.PreferenceFragmentCompat
import me.zhanghai.android.files.R

open class AccentColorPreference(context: Context, attrs: AttributeSet?) :
    DialogPreference(context, attrs) {
    private lateinit var defaultValue: String

    var value: String = AccentColor.SYSTEM
        set(value) {
            field = value
            persistString(value)
            notifyChanged()
        }

    val defaultColor: Int
        get() = AccentColor.parse(defaultValue)!!

    init {
        widgetLayoutResource = R.layout.color_preference_widget
        dialogLayoutResource = R.layout.accent_color_dialog
        setPositiveButtonText(android.R.string.ok)
        setNegativeButtonText(android.R.string.cancel)
        // Custom colours are applied with dynamic colour resources, which need Android 12.
        isVisible = DynamicColors.isDynamicColorAvailable()
    }

    override fun onGetDefaultValue(a: TypedArray, index: Int): Any? =
        a.getString(index).also { defaultValue = it!! }

    override fun onSetInitialValue(defaultValue: Any?) {
        value = getPersistedString(defaultValue as String?)
    }

    override fun getSummary(): CharSequence =
        AccentColor.parse(value)?.let { AccentColor.format(it) }
            ?: context.getString(R.string.settings_theme_color_system)

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        val swatchView = holder.findViewById(R.id.swatch) ?: return
        val color = AccentColor.parse(value)
        swatchView.isVisible = color != null
        if (color != null) {
            (swatchView.background as GradientDrawable).setColor(color)
        }
    }

    companion object {
        init {
            PreferenceFragmentCompat.registerPreferenceFragment(
                AccentColorPreference::class.java, AccentColorPreferenceDialogFragment::class.java
            )
        }
    }
}
