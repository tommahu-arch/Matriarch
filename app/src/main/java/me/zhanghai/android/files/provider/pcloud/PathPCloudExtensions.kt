/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import java8.nio.file.Path

fun PCloudAuthority.createPCloudRootPath(): Path =
    PCloudFileSystemProvider.getOrNewFileSystem(this).rootDirectory
