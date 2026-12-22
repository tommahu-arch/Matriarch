/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.os.Bundle
import android.view.MenuItem
import androidx.fragment.app.commit
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.FileNameEllipsizeActivityBinding
import me.zhanghai.android.files.ui.PreferenceFragmentCompat

/** Settings > Display long file name: where a name that does not fit is cut, with a preview. */
class FileNameEllipsizeActivity : AppActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val binding = FileNameEllipsizeActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.settings_file_name_ellipsize_title)
        if (savedInstanceState == null) {
            supportFragmentManager.commit {
                replace(R.id.container, FileNameEllipsizePreferenceFragment())
            }
        }
        Settings.FILE_NAME_ELLIPSIZE.observe(this) { binding.preview.update() }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        if (item.itemId == android.R.id.home) {
            finish()
            true
        } else {
            super.onOptionsItemSelected(item)
        }
}

class FileNameEllipsizePreferenceFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.file_name_ellipsize)
    }
}
