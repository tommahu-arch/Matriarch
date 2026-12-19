/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import kotlinx.parcelize.Parcelize
import android.os.Parcelable
import me.zhanghai.android.files.provider.common.UriAuthority

/**
 * A pCloud account: the API server it lives on (api.pcloud.com for the US, eapi.pcloud.com for
 * Europe) and its user id. The access token is not part of it, so that it never ends up in a Path.
 */
@Parcelize
data class PCloudAuthority(val host: String, val userId: Long) : Parcelable {
    fun toUriAuthority(): UriAuthority = UriAuthority(userId.toString(), host, null)

    override fun toString(): String = toUriAuthority().toString()
}
