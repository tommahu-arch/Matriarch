/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity

/** Opens pCloud's sign-in page in the browser and goes away. */
class PCloudSignInActivity : AppActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, PCloudSignIn.createAuthorizeUri()))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.storage_pcloud_no_browser, Toast.LENGTH_LONG).show()
            }
        }
        finish()
    }
}
