/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import me.zhanghai.android.files.settings.RootStrategyPreference

/**
 * The base class of the settings screens: the AndroidX one with Material dialogs for list
 * preferences, our own dialogs for the custom preferences (see [registerDialog]) and results for
 * preferences that start activities ([PreferenceActivityResultListener]). Replaces the
 * PreferenceX library's fragment.
 */
abstract class PreferenceFragmentCompat : androidx.preference.PreferenceFragmentCompat() {
    abstract fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?)

    final override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        onCreatePreferencesFix(savedInstanceState, rootKey)
    }

    // @see https://github.com/Gericop/Android-Support-Preference-V7-Fix/issues/201
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (preferenceScreen == null) {
            val preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
            setPreferenceScreen(preferenceScreen)
        }

        super.onViewCreated(view, savedInstanceState)
    }

    override fun onDisplayPreferenceDialog(preference: Preference) {
        if (parentFragmentManager.findFragmentByTag(DIALOG_FRAGMENT_TAG) != null) {
            return
        }
        val dialogFactory = dialogFactories[preference.javaClass]
        when {
            preference is RootStrategyPreference && preference.isAskingToConfirm ->
                displayPreferenceDialog(RootStrategyPreference.ConfirmDialogFragment(), preference.key)
            dialogFactory != null -> displayPreferenceDialog(dialogFactory(), preference.key)
            preference is ListPreference ->
                displayPreferenceDialog(MaterialListPreferenceDialogFragmentCompat(), preference.key)
            else -> super.onDisplayPreferenceDialog(preference)
        }
    }

    // @see androidx.preference.PreferenceFragmentCompat.onDisplayPreferenceDialog
    protected fun displayPreferenceDialog(fragment: Fragment, key: String) {
        fragment.arguments = Bundle(1).apply { putString("key", key) }
        @Suppress("DEPRECATION")
        fragment.setTargetFragment(this, 0)
        (fragment as androidx.fragment.app.DialogFragment)
            .show(parentFragmentManager, DIALOG_FRAGMENT_TAG)
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        if (preference is PreferenceActivityResultListener) {
            preference.onPreferenceClick(this, preference)
            return true
        }
        return super.onPreferenceTreeClick(preference)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        preferenceScreen?.let { deliverResult(it, requestCode, resultCode, data) }
    }

    private fun deliverResult(group: PreferenceGroup, requestCode: Int, resultCode: Int, data: Intent?) {
        for (index in 0..<group.preferenceCount) {
            val preference = group.getPreference(index)
            if (preference is PreferenceActivityResultListener) {
                preference.onActivityResult(requestCode, resultCode, data)
            }
            if (preference is PreferenceGroup) {
                deliverResult(preference, requestCode, resultCode, data)
            }
        }
    }

    companion object {
        // @see androidx.preference.PreferenceFragmentCompat.DIALOG_FRAGMENT_TAG
        private const val DIALOG_FRAGMENT_TAG = "androidx.preference.PreferenceFragment.DIALOG"

        private val dialogFactories = mutableMapOf<Class<out Preference>, () -> Fragment>()

        /** Shows the dialog [factory] makes when a preference of exactly [preferenceClass] is clicked. */
        fun registerDialog(preferenceClass: Class<out Preference>, factory: () -> Fragment) {
            dialogFactories[preferenceClass] = factory
        }
    }
}
