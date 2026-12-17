/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.content.res.TypedArray
import android.util.AttributeSet
import androidx.preference.DialogPreference
import com.takisoft.preferencex.PreferenceFragmentCompat
import java.time.Instant
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.formatWithPattern
import me.zhanghai.android.files.util.valueCompat

/** A `DateTimeFormatter` pattern for dates in the file list; empty for the system's format. */
class DatePatternPreference(context: Context, attrs: AttributeSet?) :
    DialogPreference(context, attrs) {
    var value: String = ""
        set(value) {
            field = value
            persistString(value)
            notifyChanged()
        }

    init {
        dialogLayoutResource = R.layout.date_pattern_dialog
        setPositiveButtonText(android.R.string.ok)
        setNegativeButtonText(android.R.string.cancel)
    }

    override fun onGetDefaultValue(a: TypedArray, index: Int): Any? = a.getString(index)

    override fun onSetInitialValue(defaultValue: Any?) {
        value = getPersistedString(defaultValue as String?)
    }

    override fun getSummary(): CharSequence {
        val pattern = value.trim()
        val example = if (pattern.isEmpty()) {
            null
        } else {
            Instant.now().formatWithPattern(pattern, Settings.DATE_UPPERCASE.valueCompat)
        }
        return if (example != null) {
            context.getString(R.string.settings_date_format_summary_format, pattern, example)
        } else {
            context.getString(R.string.settings_date_format_summary_system)
        }
    }

    /** Show the example again, for example after the capitals switch changed. */
    fun refreshSummary() {
        notifyChanged()
    }

    companion object {
        init {
            PreferenceFragmentCompat.registerPreferenceFragment(
                DatePatternPreference::class.java, DatePatternPreferenceDialogFragment::class.java
            )
        }
    }
}
