/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.commitNow
import me.zhanghai.android.files.R
import me.zhanghai.android.files.rclone.RcloneConfig
import java.io.IOException
import me.zhanghai.android.files.app.AppActivity

class AddRcloneRemoteDialogActivity : AppActivity() {
    // Registered here and not in the dialog fragment: the fragment's dialog did not come back
    // after the file picker.
    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(), this::onImportResult
    )

    fun launchImport() {
        importLauncher.launch(arrayOf("*/*"))
    }

    private fun onImportResult(uri: Uri?) {
        if (uri != null) {
            try {
                val text = contentResolver.openInputStream(uri)!!.use {
                    // A config file is small; a huge file is not one.
                    it.readBytes().also { bytes ->
                        if (bytes.size > MAX_CONFIG_SIZE) {
                            throw IOException("This file is too big for an rclone.conf")
                        }
                    }.toString(Charsets.UTF_8)
                }
                val count = RcloneConfig.import(text)
                Toast.makeText(
                    this, resources.getQuantityString(
                        R.plurals.storage_add_rclone_imported_format, count, count
                    ), Toast.LENGTH_SHORT
                ).show()
            } catch (e: Exception) {
                Toast.makeText(this, e.message ?: e.toString(), Toast.LENGTH_LONG).show()
            }
        }
        showDialog()
    }

    private fun showDialog() {
        supportFragmentManager.commitNow {
            supportFragmentManager.findFragmentByTag(TAG)?.let { remove(it) }
            add(AddRcloneRemoteDialogFragment(), TAG)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Calls ensureSubDecor().
        findViewById<View>(android.R.id.content)
        if (savedInstanceState == null) {
            showDialog()
        }
    }

    companion object {
        private val TAG = AddRcloneRemoteDialogFragment::class.java.name
        private const val MAX_CONFIG_SIZE = 1024 * 1024
    }
}
