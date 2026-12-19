/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import java.io.IOException
import java8.nio.file.attribute.BasicFileAttributeView
import java8.nio.file.attribute.FileTime

internal class PCloudFileAttributeView(
    private val path: PCloudPath
) : BasicFileAttributeView {
    override fun name(): String = NAME

    @Throws(IOException::class)
    override fun readAttributes(): PCloudFileAttributes =
        PCloudFileAttributes.from(PCloudClient.stat(path), path)

    override fun setTimes(
        lastModifiedTime: FileTime?,
        lastAccessTime: FileTime?,
        createTime: FileTime?
    ) {
        // pCloud cannot change the times of an existing file, apart from uploading it again, so
        // this is accepted and ignored, as foreign copy move calls it after every copy.
    }

    companion object {
        private val NAME = PCloudFileSystemProvider.SCHEME

        val SUPPORTED_NAMES = setOf("basic", NAME)
    }
}
