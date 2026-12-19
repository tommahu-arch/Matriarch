/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.content.Intent
import androidx.preference.Preference

/**
 * A preference that starts an activity for a result when it is clicked and receives the result.
 * The [PreferenceFragmentCompat] calls it; replaces the interface of the PreferenceX library.
 */
interface PreferenceActivityResultListener {
    fun onPreferenceClick(fragment: PreferenceFragmentCompat, preference: Preference)

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?)
}
