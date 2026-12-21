/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

/** The JNI entry points of `librclone.so` (rclone/wrapper/jni.c). Use [Rclone] instead. */
internal object RcloneNative {
    @JvmStatic
    external fun initialize()

    /** Returns the status as digits, a newline and the output, all UTF-8. */
    @JvmStatic
    external fun rpc(method: ByteArray, input: ByteArray): ByteArray?
}
