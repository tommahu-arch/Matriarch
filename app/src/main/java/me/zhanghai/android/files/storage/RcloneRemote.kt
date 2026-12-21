/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import java8.nio.file.Path
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.provider.webdav.client.Authority
import me.zhanghai.android.files.provider.webdav.client.Protocol
import me.zhanghai.android.files.provider.webdav.createWebDavRootPath
import me.zhanghai.android.files.rclone.RcloneServers
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.valueCompat
import kotlin.random.Random

/**
 * A remote of the imported rclone config. rclone serves it as WebDAV on 127.0.0.1 ([port], with
 * [password]), started on first use ([RcloneServers]), and the WebDAV provider does the rest.
 */
@Parcelize
class RcloneRemote(
    override val id: Long,
    override val customName: String?,
    val remoteName: String,
    /** The folder of the remote to show as the root, without a leading slash. */
    val remotePath: String,
    val port: Int,
    val password: String
) : Storage() {
    constructor(
        id: Long?,
        customName: String?,
        remoteName: String,
        remotePath: String
    ) : this(
        id ?: Random.nextLong(), customName, remoteName, remotePath, randomPort(), randomPassword()
    )

    override val iconRes: Int
        @DrawableRes
        get() = R.drawable.cloud_icon_white_24dp

    override fun getDefaultName(context: Context): String =
        if (remotePath.isEmpty()) remoteName else "$remoteName/$remotePath"

    override val description: String
        get() = context().getString(R.string.storage_rclone_description_format, fs)

    private fun context(): Context = me.zhanghai.android.files.app.application

    /** What rclone is given as the file system. */
    val fs: String
        get() = "$remoteName:$remotePath"

    val authority: Authority
        get() = Authority(Protocol.DAV, "127.0.0.1", port, RcloneServers.USERNAME)

    override val path: Path
        get() = authority.createWebDavRootPath()

    override fun createEditIntent(): Intent =
        CredentialGate.protect(
            EditRcloneRemoteDialogActivity::class.createIntent()
                .putArgs(EditRcloneRemoteDialogFragment.Args(this))
        )

    companion object {
        private const val FIRST_PORT = 38500
        private const val PORT_COUNT = 500

        private fun randomPort(): Int {
            val used = me.zhanghai.android.files.settings.Settings.STORAGES.valueCompat
                .mapNotNull { (it as? RcloneRemote)?.port }.toSet()
            return (FIRST_PORT until FIRST_PORT + PORT_COUNT).filter { it !in used }.random()
        }

        private fun randomPassword(): String {
            val bytes = ByteArray(24).also { java.security.SecureRandom().nextBytes(it) }
            return android.util.Base64.encodeToString(
                bytes, android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE
            )
        }

        fun find(authority: Authority): RcloneRemote? =
            me.zhanghai.android.files.settings.Settings.STORAGES.valueCompat
                .firstOrNull { it is RcloneRemote && it.authority == authority } as RcloneRemote?
    }
}
