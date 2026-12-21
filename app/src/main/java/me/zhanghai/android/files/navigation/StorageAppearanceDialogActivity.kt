/*
 * Copyright (c) 2026 tommahu and Claude
 *
 * This file is part of Matriarch and is licensed under the GPL-3.0.
 */

package me.zhanghai.android.files.navigation

import android.os.Bundle
import android.view.View
import androidx.fragment.app.commit
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.putArgs

class StorageAppearanceDialogActivity : AppActivity() {
    private val args by args<StorageAppearanceDialogFragment.Args>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Calls ensureSubDecor().
        findViewById<View>(android.R.id.content)
        if (savedInstanceState == null) {
            val fragment = StorageAppearanceDialogFragment().putArgs(args)
            supportFragmentManager.commit {
                add(fragment, StorageAppearanceDialogFragment::class.java.name)
            }
        }
    }
}
