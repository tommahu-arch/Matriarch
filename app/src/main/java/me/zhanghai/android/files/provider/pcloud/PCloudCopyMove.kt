/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import java.io.IOException
import java8.nio.file.FileAlreadyExistsException
import java8.nio.file.NoSuchFileException
import java8.nio.file.StandardCopyOption
import me.zhanghai.android.files.provider.common.CopyOptions
import me.zhanghai.android.files.provider.common.DeferredUploadProgress
import me.zhanghai.android.files.provider.common.copyTo

internal object PCloudCopyMove {
    @Throws(IOException::class)
    fun copy(source: PCloudPath, target: PCloudPath, copyOptions: CopyOptions) {
        if (copyOptions.atomicMove) {
            throw UnsupportedOperationException(StandardCopyOption.ATOMIC_MOVE.toString())
        }
        val sourceEntry = PCloudClient.stat(source)
        val targetEntry = PCloudClient.statOrNull(target)
        if (targetEntry != null) {
            if (source == target) {
                copyOptions.progressListener?.invoke(sourceEntry.size)
                return
            }
            if (!copyOptions.replaceExisting) {
                throw FileAlreadyExistsException(source.toString(), target.toString(), null)
            }
            // A file replaces a file when it is copied, anything else has to make room first.
            if (sourceEntry.isDirectory || targetEntry.isDirectory) {
                PCloudClient.delete(target)
            }
        }
        when {
            sourceEntry.isDirectory -> {
                PCloudClient.createDirectory(target)
                copyOptions.progressListener?.invoke(sourceEntry.size)
            }
            source.authority == target.authority -> {
                PCloudClient.copyFile(source, target)
                copyOptions.progressListener?.invoke(sourceEntry.size)
            }
            else -> {
                // Another pCloud account: go through this device.
                PCloudClient.openInputStream(source).use { input ->
                    var successful = false
                    try {
                        val deferred =
                            DeferredUploadProgress(copyOptions.progressListener, sourceEntry.size)
                        val output = PCloudClient.UploadOutputStream(target)
                        var copied = false
                        try {
                            input.copyTo(
                                output, copyOptions.progressIntervalMillis, deferred.writeListener
                            )
                            copied = true
                        } finally {
                            if (!copied) {
                                deferred.abort()
                            }
                            DeferredUploadProgress.current.set(deferred)
                            try {
                                output.close()
                            } finally {
                                DeferredUploadProgress.current.remove()
                            }
                        }
                        deferred.finish()
                        successful = true
                    } finally {
                        if (!successful) {
                            try {
                                PCloudClient.delete(target)
                            } catch (e: IOException) {
                                // The upload did not happen, so there may be nothing to delete.
                            }
                        }
                    }
                }
            }
        }
    }

    @Throws(IOException::class)
    fun move(source: PCloudPath, target: PCloudPath, copyOptions: CopyOptions) {
        val sourceEntry = PCloudClient.stat(source)
        val targetEntry = PCloudClient.statOrNull(target)
        if (targetEntry != null) {
            if (source == target) {
                copyOptions.progressListener?.invoke(sourceEntry.size)
                return
            }
            if (!copyOptions.replaceExisting) {
                throw FileAlreadyExistsException(source.toString(), target.toString(), null)
            }
            // A file replaces a file atomically when it is renamed over it.
            if (sourceEntry.isDirectory || targetEntry.isDirectory) {
                PCloudClient.delete(target)
            }
        }
        if (source.authority == target.authority) {
            try {
                PCloudClient.move(source, target, sourceEntry.isDirectory)
                copyOptions.progressListener?.invoke(sourceEntry.size)
                return
            } catch (e: IOException) {
                if (copyOptions.atomicMove || e is NoSuchFileException) {
                    throw e
                }
            }
        } else if (copyOptions.atomicMove) {
            throw java8.nio.file.AtomicMoveNotSupportedException(
                source.toString(), target.toString(), "Different pCloud accounts"
            )
        }
        copy(source, target, CopyOptions(
            copyOptions.replaceExisting, true, false, true, copyOptions.progressIntervalMillis,
            copyOptions.progressListener
        ))
        PCloudClient.delete(source)
    }
}
