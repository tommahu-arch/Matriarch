/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.common

import java8.nio.file.attribute.FileTime

/**
 * The modification time of the file that is being copied to storage which can only be given the
 * time when the data is sent, not set afterwards (pCloud takes `mtime` on the upload, WebDAV
 * servers such as rclone's, Nextcloud and ownCloud take an `X-OC-Mtime` header on the PUT; a
 * PROPPATCH of the date is refused by most of them). The copy sets it on its thread around
 * opening, writing and closing the target; the provider reads it there.
 */
object SourceTimes {
    val lastModified = ThreadLocal<FileTime?>()

    inline fun <T> withLastModified(time: FileTime?, block: () -> T): T {
        lastModified.set(time)
        try {
            return block()
        } finally {
            lastModified.remove()
        }
    }
}
