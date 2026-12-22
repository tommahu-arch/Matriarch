/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.os.Build
import android.os.Bundle
import androidx.preference.SwitchPreferenceCompat
import me.zhanghai.android.files.R
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.security.MasterKey
import me.zhanghai.android.files.util.showToast
import me.zhanghai.android.files.theme.custom.CustomThemeHelper
import me.zhanghai.android.files.theme.night.NightMode
import me.zhanghai.android.files.theme.night.NightModeHelper
import me.zhanghai.android.files.ui.PreferenceFragmentCompat

class SettingsPreferenceFragment : PreferenceFragmentCompat() {
    private lateinit var localePreference: LocalePreference

    override fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.settings)

        setUpSecurityRequireUnlock()

        localePreference = preferenceScreen.findPreference(getString(R.string.pref_key_locale))!!
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            localePreference.setApplicationLocalesPre33 = { locales ->
                val activity = requireActivity() as SettingsActivity
                activity.setApplicationLocalesPre33(locales)
            }
        }
    }

    /** Turning the fingerprint requirement on or off needs the fingerprint itself. */
    private fun setUpSecurityRequireUnlock() {
        val preference = preferenceScreen.findPreference<SwitchPreferenceCompat>(
            getString(R.string.pref_key_security_require_unlock)
        ) ?: return
        preference.setOnPreferenceChangeListener { _, newValue ->
            val turnOn = newValue == true
            if (turnOn && !CredentialGate.isAvailable(requireContext())) {
                showToast(R.string.settings_security_require_unlock_unavailable)
                false
            } else if (!turnOn && MasterKey.isUnlockedByAuth) {
                // The key is in memory: wrap it with the plain key, the data stays as it is.
                MasterKey.wrapPlain()
                true
            } else {
                CredentialGate.authenticate(
                    requireActivity(), getString(R.string.security_unlock_title)
                ) {
                    if (!turnOn) {
                        MasterKey.wrapPlain()
                    }
                    preference.isChecked = turnOn
                }
                false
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

        // The grid lines are set on their own screen.
        findPreference<GridLinesPreference>("key_grid_lines_row")?.refresh()
        findPreference<UsageRingPreference>("key_usage_ring_row")?.refresh()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Refresh locale preference summary because we aren't notified for an external change
            // between system default and the locale that's the current system default.
            localePreference.notifyChanged()
        }
    }
}
