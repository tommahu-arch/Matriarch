/*
 * Copyright (c) 2023 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive

import android.content.Context
import java8.nio.file.Path
import me.zhanghai.android.files.fileaction.ArchivePasswordDialogActivity
import me.zhanghai.android.files.fileaction.ArchivePasswordDialogFragment
import me.zhanghai.android.files.provider.common.UserAction
import me.zhanghai.android.files.provider.common.UserActionRequiredException
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.putArgs
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume

class ArchivePasswordRequiredException(
    private val file: Path,
    private val reason: String?
) :
    UserActionRequiredException(file.toString(), null, reason) {

    /** The same exception for the path inside the archive file system, which the password dialog needs. */
    fun forFile(newFile: Path): ArchivePasswordRequiredException =
        if (newFile == file) this else ArchivePasswordRequiredException(newFile, reason).also { it.initCause(this) }

    override fun getUserAction(continuation: Continuation<Boolean>, context: Context): UserAction {
        return UserAction(
            ArchivePasswordDialogActivity::class.createIntent().putArgs(
                ArchivePasswordDialogFragment.Args(file) { continuation.resume(it) }
            ), ArchivePasswordDialogFragment.getTitle(context),
            ArchivePasswordDialogFragment.getMessage(file, context)
        )
    }
}
