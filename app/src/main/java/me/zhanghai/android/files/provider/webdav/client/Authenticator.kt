/*
 * Copyright (c) 2024 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.webdav.client

interface Authenticator {
    fun getAuthentication(authority: Authority): Authentication?

    /**
     * Called before every request, ahead of the connection (authentication only happens after it),
     * for an authority whose server has to be started first. Throws an [java.io.IOException].
     */
    fun prepare(authority: Authority) {}
}
