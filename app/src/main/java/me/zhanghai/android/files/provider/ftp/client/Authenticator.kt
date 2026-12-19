/*
 * Copyright (c) 2022 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.ftp.client

interface Authenticator {
    /** Called before every use of a connection; throws if the user must unlock saved credentials. */
    fun ensureAccess(authority: Authority) {}

    fun getPassword(authority: Authority): String?
}
