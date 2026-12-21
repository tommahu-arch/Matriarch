/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.linux

import android.util.Base64
import java.io.File
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.provider.pcloud.PCloudTempFiles
import me.zhanghai.android.files.provider.common.ByteString

/**
 * The `.matriarch-<random>.part` files that safe local copies are writing right now, one path per
 * line (Base64, as paths are bytes) in `noBackupFilesDir/active_part_files`. A copy that ends
 * normally or with an error removes its file and its line; if the process is killed in between,
 * the line is what lets the next start find the file and wipe it, wherever it is.
 *
 * Copies done in the root process are not recorded (it has no app storage); a kill there leaves
 * the file where it is.
 */
object PartFileJournal {
    private val PATH_PATTERN = Regex("/\\.matriarch-[0-9a-f]+\\.part$")

    private fun file(): File? =
        try {
            File(application.noBackupFilesDir, "active_part_files")
        } catch (e: Throwable) {
            null
        }

    @Synchronized
    fun register(path: ByteString) {
        val file = file() ?: return
        try {
            val line = Base64.encodeToString(path.toBytes(), Base64.NO_WRAP)
            java.io.FileOutputStream(file, true).use {
                it.write((line + "\n").toByteArray())
                it.fd.sync()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @Synchronized
    fun unregister(path: ByteString) {
        val file = file() ?: return
        if (!file.isFile) {
            return
        }
        try {
            val line = Base64.encodeToString(path.toBytes(), Base64.NO_WRAP)
            val rest = file.readLines().filter { it.isNotEmpty() && it != line }
            if (rest.isEmpty()) {
                file.delete()
            } else {
                file.writeText(rest.joinToString("\n", postfix = "\n"))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /** At app start: wipes and forgets every file a process that ended left behind. */
    fun sweep() {
        val file = file() ?: return
        val paths = synchronized(this) {
            if (!file.isFile) {
                return
            }
            val lines = file.readLines().filter { it.isNotEmpty() }
            // Only what was read now is forgotten; a copy that starts later adds its own line.
            val remaining = file.readLines().filter { it.isNotEmpty() && it !in lines }
            if (remaining.isEmpty()) file.delete() else file.writeText(remaining.joinToString("\n", postfix = "\n"))
            lines
        }
        for (line in paths) {
            try {
                val path = String(Base64.decode(line, Base64.NO_WRAP), Charsets.UTF_8)
                // Never touch anything that is not one of ours.
                if (PATH_PATTERN.containsMatchIn(path)) {
                    PCloudTempFiles.wipe(File(path))
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
