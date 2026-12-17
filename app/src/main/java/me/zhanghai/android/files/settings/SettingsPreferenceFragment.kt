/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.os.Build
import android.os.Bundle
import androidx.preference.EditTextPreference
import androidx.preference.Preference
import java.time.Instant
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.formatWithPattern
import me.zhanghai.android.files.theme.custom.CustomThemeHelper
import me.zhanghai.android.files.theme.night.NightMode
import me.zhanghai.android.files.theme.night.NightModeHelper
import me.zhanghai.android.files.ui.PreferenceFragmentCompat
import me.zhanghai.android.files.util.showToast
import me.zhanghai.android.files.util.valueCompat

class SettingsPreferenceFragment : PreferenceFragmentCompat() {
    private lateinit var localePreference: LocalePreference

    override fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.settings)

        val dateFormatPreference =
            preferenceScreen.findPreference<EditTextPreference>(
                getString(R.string.pref_key_date_format)
            )!!
        val dateFormatSummaryProvider =
            Preference.SummaryProvider<EditTextPreference> { preference ->
                val pattern = preference.text.orEmpty().trim()
                val example = if (pattern.isEmpty()) {
                    null
                } else {
                    Instant.now().formatWithPattern(pattern, Settings.DATE_UPPERCASE.valueCompat)
                }
                if (example != null) {
                    getString(R.string.settings_date_format_summary_format, pattern, example)
                } else {
                    getString(R.string.settings_date_format_summary_system)
                }
            }
        dateFormatPreference.setOnPreferenceChangeListener { _, newValue ->
            val pattern = (newValue as String).trim()
            val valid = pattern.isEmpty() ||
                Instant.now().formatWithPattern(pattern, false) != null
            if (!valid) {
                showToast(R.string.settings_date_format_invalid)
            }
            valid
        }
        // Setting the provider again refreshes the example when the capitals switch changes.
        Settings.DATE_UPPERCASE.observe(this) {
            dateFormatPreference.summaryProvider = dateFormatSummaryProvider
        }

        localePreference = preferenceScreen.findPreference(getString(R.string.pref_key_locale))!!
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            localePreference.setApplicationLocalesPre33 = { locales ->
                val activity = requireActivity() as SettingsActivity
                activity.setApplicationLocalesPre33(locales)
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        super.onActivityCreated(savedInstanceState)

        val viewLifecycleOwner = viewLifecycleOwner
        // The following may end up passing the same lambda instance to the observer because it has
        // no capture, and result in an IllegalArgumentException "Cannot add the same observer with
        // different lifecycles" if activity is finished and instantly started again. To work around
        // this, always use an instance method reference.
        // https://stackoverflow.com/a/27524543
        //Settings.ACCENT_COLOR.observe(viewLifecycleOwner) { CustomThemeHelper.sync() }
        //Settings.NIGHT_MODE.observe(viewLifecycleOwner) { NightModeHelper.sync() }
        //Settings.BLACK_NIGHT_MODE.observe(viewLifecycleOwner) { CustomThemeHelper.sync() }
        Settings.ACCENT_COLOR.observe(viewLifecycleOwner, this::onAccentColorChanged)
        Settings.NIGHT_MODE.observe(viewLifecycleOwner, this::onNightModeChanged)
        Settings.BLACK_NIGHT_MODE.observe(viewLifecycleOwner, this::onBlackNightModeChanged)
    }

    private fun onAccentColorChanged(accentColor: String) {
        CustomThemeHelper.sync()
    }

    private fun onNightModeChanged(nightMode: NightMode) {
        NightModeHelper.sync()
    }

    private fun onBlackNightModeChanged(blackNightMode: Boolean) {
        CustomThemeHelper.sync()
    }

    override fun onResume() {
        super.onResume()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Refresh locale preference summary because we aren't notified for an external change
            // between system default and the locale that's the current system default.
            localePreference.notifyChanged()
        }
    }
}
