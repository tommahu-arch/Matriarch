/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.os.Bundle
import android.view.View
import androidx.fragment.app.commit
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.putArgs

class EditPCloudAccountDialogActivity : AppActivity() {
    private val args by args<EditPCloudAccountDialogFragment.Args>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Calls ensureSubDecor().
        findViewById<View>(android.R.id.content)
        if (savedInstanceState == null) {
            val fragment = EditPCloudAccountDialogFragment().putArgs(args)
            supportFragmentManager.commit {
                add(fragment, EditPCloudAccountDialogFragment::class.java.name)
            }
        }
    }
}
