/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.os.Bundle
import android.view.MenuItem
import androidx.fragment.app.commit
import androidx.preference.Preference
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.UsageRingActivityBinding
import me.zhanghai.android.files.ui.PreferenceFragmentCompat

/** Settings > Usage ring in the drawer: the levels where the ring turns to the warning and critical colors. */
class UsageRingActivity : AppActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val binding = UsageRingActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.settings_drawer_usage_ring_title)
        val update = { binding.preview.update() }
        for (setting in listOf(
            Settings.DRAWER_USAGE_RING, Settings.DRAWER_USAGE_WARNING_PERCENT,
            Settings.DRAWER_USAGE_CRITICAL_PERCENT, Settings.DRAWER_USAGE_WARNING_COLOR,
            Settings.DRAWER_USAGE_CRITICAL_COLOR
        )) {
            setting.observe(this) { update() }
        }
        if (savedInstanceState == null) {
            supportFragmentManager.commit {
                replace(R.id.container, UsageRingPreferenceFragment())
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        if (item.itemId == android.R.id.home) {
            finish()
            true
        } else {
            super.onOptionsItemSelected(item)
        }
}

class UsageRingPreferenceFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.usage_ring)

        val others = listOf(
            R.string.pref_key_drawer_usage_warning_percent,
            R.string.pref_key_drawer_usage_warning_color,
            R.string.pref_key_drawer_usage_critical_percent,
            R.string.pref_key_drawer_usage_critical_color
        ).map { findPreference<Preference>(getString(it))!! }
        Settings.DRAWER_USAGE_RING.observe(this) { on -> others.forEach { it.isEnabled = on } }
    }
}
