/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.provider.common.DeferredUploadProgress

/**
 * The temporary files that writes to pCloud go to until they are uploaded. They hold a clear copy
 * of the user's data, so they live in a folder of their own in the private no-backup storage (not
 * the cache, which Android may empty in the middle of a transfer) and are overwritten with zeros
 * before they are deleted. Overwriting is best effort on flash storage; the phone's file
 * encryption is what protects blocks that were not reached.
 */
object PCloudTempFiles {
    val directory: File
        get() = File(application.noBackupFilesDir, "pcloud-upload").apply { mkdirs() }

    fun create(): File = File.createTempFile("upload", ".tmp", directory)

    /** Overwrites [file] with zeros, then deletes it; retries once and says so if it stays. */
    fun wipe(file: File) {
        if (!file.exists()) {
            return
        }
        try {
            RandomAccessFile(file, "rw").use {
                val zeros = ByteArray(64 * 1024)
                var left = it.length()
                it.seek(0)
                while (left > 0) {
                    val n = minOf(left, zeros.size.toLong()).toInt()
                    it.write(zeros, 0, n)
                    left -= n
                }
                it.fd.sync()
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
        if (!file.delete() && file.exists()) {
            Thread.sleep(50)
            if (!file.delete() && file.exists()) {
                System.err.println("Could not delete the temporary upload file ${file.name}")
            }
        }
    }

    fun sha1(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return hex(digest.digest())
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    /**
     * At app start: nothing can be uploading then, so whatever is here was left by an ended
     * process. Files of uploads that were in phase 2 and are still whole are kept for the "upload
     * again" offer ([PCloudUploadJournal]); everything else is wiped.
     */
    fun sweep() {
        val keep = PCloudUploadJournal.default.validEntries(
            PCloudUploadJournal.MAX_AGE_MILLIS, System.currentTimeMillis(), ::wipe
        ).map { it.tempName }.toSet()
        directory.listFiles()?.forEach {
            if (!it.name.startsWith(PCloudUploadJournal.FILE_NAME) && it.name !in keep) {
                wipe(it)
            }
        }
        // Where older versions put them.
        application.cacheDir.listFiles { f -> f.name.startsWith("pcloud-upload") }?.forEach { wipe(it) }
    }

    /**
     * Throws instead of uploading when the copy was cancelled or has failed: a half file must not
     * reach pCloud just because the output is closed on the way out.
     */
    @Throws(IOException::class)
    fun checkMayUpload() {
        if (Thread.currentThread().isInterrupted ||
            DeferredUploadProgress.current.get()?.isAborted == true) {
            throw InterruptedIOException("Upload cancelled")
        }
    }
}
