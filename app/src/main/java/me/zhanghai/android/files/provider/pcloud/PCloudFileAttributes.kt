/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import android.os.Parcelable
import java8.nio.file.attribute.FileTime
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.WriteWith
import me.zhanghai.android.files.provider.common.AbstractBasicFileAttributes
import me.zhanghai.android.files.provider.common.BasicFileType
import me.zhanghai.android.files.provider.common.FileTimeParceler

@Parcelize
internal data class PCloudFileAttributes(
    override val lastModifiedTime: @WriteWith<FileTimeParceler> FileTime,
    override val lastAccessTime: @WriteWith<FileTimeParceler> FileTime,
    override val creationTime: @WriteWith<FileTimeParceler> FileTime,
    override val type: BasicFileType,
    override val size: Long,
    override val fileKey: Parcelable
) : AbstractBasicFileAttributes() {
    companion object {
        fun from(entry: PCloudClient.Entry, path: PCloudPath): PCloudFileAttributes {
            val lastModifiedTime = FileTime.from(entry.modified)
            return PCloudFileAttributes(
                lastModifiedTime, lastModifiedTime, FileTime.from(entry.created),
                if (entry.isDirectory) BasicFileType.DIRECTORY else BasicFileType.REGULAR_FILE,
                entry.size, path
            )
        }
    }
}
