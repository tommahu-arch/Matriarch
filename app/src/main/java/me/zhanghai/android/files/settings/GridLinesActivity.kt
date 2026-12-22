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
import me.zhanghai.android.files.databinding.GridLinesActivityBinding
import me.zhanghai.android.files.filelist.GridLines
import me.zhanghai.android.files.ui.PreferenceFragmentCompat

/** Settings > Grid lines: thickness, style and colour of the lines under the file rows, with a preview. */
class GridLinesActivity : AppActivity() {
    private lateinit var binding: GridLinesActivityBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = GridLinesActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.settings_grid_title)
        if (savedInstanceState == null) {
            supportFragmentManager.commit {
                replace(R.id.container, GridLinesPreferenceFragment())
            }
        }
        val update = { binding.preview.update(GridLines.current()) }
        Settings.GRID_ENABLED.observe(this) { update() }
        Settings.GRID_WIDTH.observe(this) { update() }
        Settings.GRID_STYLE.observe(this) { update() }
        Settings.GRID_COLOR_MODE.observe(this) { update() }
        Settings.GRID_COLOR.observe(this) { update() }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        if (item.itemId == android.R.id.home) {
            finish()
            true
        } else {
            super.onOptionsItemSelected(item)
        }
}

class GridLinesPreferenceFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.grid_lines)

        val mode = findPreference<Preference>(getString(R.string.pref_key_grid_color_mode))!!
        val color = findPreference<Preference>(getString(R.string.pref_key_grid_color))!!
        val others = listOf(
            findPreference<Preference>(getString(R.string.pref_key_grid_width))!!,
            findPreference<Preference>(getString(R.string.pref_key_grid_style))!!,
            mode
        )
        val update = {
            val on = Settings.GRID_ENABLED.value != false
            others.forEach { it.isEnabled = on }
            val custom = Settings.GRID_COLOR_MODE.value == "custom"
            color.isEnabled = on && custom
            // Explains where the automatic colour comes from.
            mode.summary = if (custom) {
                getString(R.string.settings_grid_color_mode_custom)
            } else {
                getString(R.string.settings_grid_color_auto_summary)
            }
        }
        Settings.GRID_ENABLED.observe(this) { update() }
        Settings.GRID_COLOR_MODE.observe(this) { update() }
    }
}
