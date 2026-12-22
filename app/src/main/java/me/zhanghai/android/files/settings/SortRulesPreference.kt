/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.util.AttributeSet
import android.widget.Toast
import androidx.preference.Preference
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.compat.PreferenceManagerCompat
import me.zhanghai.android.files.filelist.FileSortOptions

/** Settings row that, after asking, takes back every saved sort rule: the default and each folder's own. */
class SortRulesPreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {
    init {
        isPersistent = false
    }

    override fun onClick() {
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.settings_sort_rules_reset_title)
            .setMessage(R.string.settings_sort_rules_reset_message)
            .setPositiveButton(R.string.settings_sort_rules_reset_action) { _, _ ->
                reset()
                Toast.makeText(context, R.string.settings_sort_rules_reset_done, Toast.LENGTH_SHORT)
                    .show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    companion object {
        /** Removes the sort and view choices of all folders, and sets the default sort back. */
        fun reset() {
            // The per-folder settings are the "path" file next to the default one.
            val name = "${PreferenceManagerCompat.getDefaultSharedPreferencesName(application)}_path"
            application.getSharedPreferences(name, PreferenceManagerCompat.defaultSharedPreferencesMode)
                .edit()
                .clear()
                .apply()
            Settings.FILE_LIST_SORT_OPTIONS.putValue(
                FileSortOptions(FileSortOptions.By.NAME, FileSortOptions.Order.ASCENDING, true)
            )
        }
    }
}
