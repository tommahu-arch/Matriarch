/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.os.Bundle
import android.widget.Toast
import java.io.IOException
import kotlin.concurrent.thread
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.filelist.FileListActivity

/** Where the browser comes back to by the custom scheme, if the loopback address was not usable. */
class PCloudRedirectActivity : AppActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val data = intent?.data
        // The token comes in the fragment, errors in the query; accept either place.
        val response = data?.encodedFragment ?: data?.encodedQuery
        if (response == null) {
            fail(null)
            return
        }
        Toast.makeText(this, R.string.storage_pcloud_signing_in, Toast.LENGTH_SHORT).show()
        thread {
            try {
                val account = PCloudSignIn.addAccount(response)
                runOnUiThread {
                    Toast.makeText(
                        this, getString(R.string.storage_pcloud_added_format, account.email),
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(FileListActivity.createViewIntent(account.path))
                    finish()
                }
            } catch (e: IOException) {
                runOnUiThread { fail(e.message) }
            }
        }
    }

    private fun fail(reason: String?) {
        Toast.makeText(
            this, getString(R.string.storage_pcloud_sign_in_failed_format, reason.orEmpty()),
            Toast.LENGTH_LONG
        ).show()
        finish()
    }
}
