/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import androidx.fragment.app.FragmentActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.net.URI
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.asFileSize
import me.zhanghai.android.files.filejob.FileJobService
import me.zhanghai.android.files.provider.pcloud.PCloudTempFiles
import me.zhanghai.android.files.provider.pcloud.PCloudUploadJournal

/**
 * At launch: if uploads to pCloud were interrupted while their data was complete in the cache
 * ([PCloudUploadJournal]), offers to send them again or to discard them.
 */
object PCloudUploadPrompt {
    fun showIfNeeded(activity: FragmentActivity) {
        Thread {
            val entries = try {
                PCloudUploadJournal.default.validEntries(
                    PCloudUploadJournal.MAX_AGE_MILLIS, System.currentTimeMillis(), PCloudTempFiles::wipe
                )
            } catch (e: Exception) {
                e.printStackTrace()
                emptyList()
            }
            if (entries.isNotEmpty()) {
                activity.runOnUiThread {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        show(activity, entries)
                    }
                }
            }
        }.start()
    }

    private fun show(activity: FragmentActivity, entries: List<PCloudUploadJournal.Entry>) {
        val list = entries.joinToString("\n") {
            val folder = try {
                URI.create(it.uri).path.substringBeforeLast('/').ifEmpty { "/" }
            } catch (e: Exception) {
                ""
            }
            "• ${it.name} (${it.size.asFileSize().formatHumanReadable(activity)}) → pCloud $folder"
        }
        val ids = entries.map { it.id }
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.pcloud_upload_again_title)
            .setMessage(activity.getString(R.string.pcloud_upload_again_message_format, list))
            .setPositiveButton(R.string.pcloud_upload_again_send) { _, _ ->
                FileJobService.uploadCachedFiles(ids, activity)
            }
            .setNegativeButton(R.string.pcloud_upload_again_discard) { _, _ ->
                Thread {
                    val journal = PCloudUploadJournal.default
                    for (entry in journal.entries().filter { it.id in ids }) {
                        PCloudTempFiles.wipe(java.io.File(PCloudTempFiles.directory, entry.tempName))
                        journal.remove(entry.id)
                    }
                }.start()
            }
            .setNeutralButton(R.string.pcloud_upload_again_later, null)
            .show()
    }
}
