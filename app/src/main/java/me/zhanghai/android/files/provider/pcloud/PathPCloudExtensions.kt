/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import java8.nio.file.Path

fun PCloudAuthority.createPCloudRootPath(): Path =
    PCloudFileSystemProvider.getOrNewFileSystem(this).rootDirectory

/**
 * A thumbnail made by the pCloud servers, so that the file does not have to be downloaded.
 * The caller has to close the response.
 */
fun Path.getPCloudThumbnail(width: Int, height: Int): okhttp3.Response =
    PCloudClient.getThumbnail(this as PCloudPath, width, height)
