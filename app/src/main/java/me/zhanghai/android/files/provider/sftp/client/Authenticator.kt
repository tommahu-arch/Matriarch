/*
 * Copyright (c) 2021 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.sftp.client

interface Authenticator {
    /** Called before every use of a connection; throws if the user must unlock saved credentials. */
    fun ensureAccess(authority: Authority) {}

    fun getAuthentication(authority: Authority): Authentication?
}
