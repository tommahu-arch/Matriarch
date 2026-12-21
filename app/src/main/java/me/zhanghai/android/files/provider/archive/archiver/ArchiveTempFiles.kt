/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive.archiver

import java.io.File
import me.zhanghai.android.files.app.application

/**
 * Where archives are built when they go to a place that cannot be written at random (remote storage): a folder of the
 * app, emptied at app start in case a process ended in the middle.
 */
object ArchiveTempFiles {
    private val root: File
        get() = File(application.noBackupFilesDir, "archive-temp")

    /** A new, empty folder for one job. */
    fun newDirectory(): File = File(root, java.util.UUID.randomUUID().toString()).apply { mkdirs() }

    fun sweep() {
        root.deleteRecursively()
    }
}
