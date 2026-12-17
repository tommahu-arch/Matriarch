package me.zhanghai.android.files.theme.custom

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.GridView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import me.zhanghai.android.files.R
import me.zhanghai.android.files.colorpicker.ColorPaletteAdapter
import me.zhanghai.android.files.compat.getColorCompat
import me.zhanghai.android.files.ui.MaterialPreferenceDialogFragmentCompat
import me.zhanghai.android.files.util.withTheme

/** A hex field with preset swatches, and a button to use the system colours instead. */
open class AccentColorPreferenceDialogFragment : MaterialPreferenceDialogFragmentCompat() {
    override val preference: AccentColorPreference
        get() = super.preference as AccentColorPreference

    private var initialText: String? = null

    private lateinit var hexEdit: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        initialText = savedInstanceState?.getString(STATE_TEXT)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putString(STATE_TEXT, hexEdit.text.toString())
    }

    override fun onCreateDialogView(context: Context): View? =
        super.onCreateDialogView(context.withTheme(theme))

    override fun onBindDialogView(view: View) {
        super.onBindDialogView(view)

        hexEdit = ViewCompat.requireViewById(view, R.id.hex)
        val paletteGrid = ViewCompat.requireViewById<GridView>(view, R.id.palette)
        val context = view.context
        val colors = intArrayOf(preference.defaultColor) +
            PRESET_COLOR_RESOURCES.map { context.getColorCompat(it) }
        paletteGrid.adapter = ColorPaletteAdapter(colors)
        paletteGrid.setOnItemClickListener { _, _, position, _ ->
            hexEdit.setText(AccentColor.format(colors[position]))
        }
        hexEdit.doAfterTextChanged { text ->
            val color = AccentColor.parse(text.toString())
            paletteGrid.clearChoices()
            val position = colors.indexOfFirst { it == color }
            if (position != -1) {
                paletteGrid.setItemChecked(position, true)
            }
            paletteGrid.invalidateViews()
            updatePositiveButton()
        }
        hexEdit.setText(
            initialText
                ?: AccentColor.format(
                    AccentColor.parse(preference.value) ?: preference.defaultColor
                )
        )
    }

    override fun onPrepareDialogBuilder(builder: AlertDialog.Builder) {
        super.onPrepareDialogBuilder(builder)

        builder.setNeutralButton(neutralButtonTextRes) { _, _ ->
            preference.value = neutralValue
            onValueSet()
        }
    }

    override fun onStart() {
        super.onStart()

        updatePositiveButton()
    }

    private fun updatePositiveButton() {
        val button = (dialog as AlertDialog?)?.getButton(AlertDialog.BUTTON_POSITIVE) ?: return
        button.isEnabled = AccentColor.parse(hexEdit.text.toString()) != null
    }

    override fun onDialogClosed(positiveResult: Boolean) {
        if (!positiveResult) {
            return
        }
        val color = AccentColor.parse(hexEdit.text.toString()) ?: return
        preference.value = AccentColor.format(color)
        onValueSet()
    }

    protected open val neutralButtonTextRes: Int
        get() = R.string.settings_theme_color_system

    protected open val neutralValue: String
        get() = AccentColor.SYSTEM

    protected open fun onValueSet() {}

    companion object {
        private const val STATE_TEXT = "text"

        private val PRESET_COLOR_RESOURCES = listOf(
            R.color.material_red,
            R.color.material_pink,
            R.color.material_purple,
            R.color.material_deep_purple,
            R.color.material_indigo,
            R.color.material_blue,
            R.color.material_light_blue,
            R.color.material_cyan,
            R.color.material_teal,
            R.color.material_green,
            R.color.material_light_green,
            R.color.material_lime,
            R.color.material_yellow,
            R.color.material_amber,
            R.color.material_orange,
            R.color.material_deep_orange,
            R.color.material_brown,
            R.color.material_grey,
            R.color.material_blue_grey
        )
    }
}
