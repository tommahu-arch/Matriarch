/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import java8.nio.file.Path
import kotlin.random.Random
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.provider.pcloud.PCloudAuthority
import me.zhanghai.android.files.provider.pcloud.createPCloudRootPath
import me.zhanghai.android.files.security.CredentialGate
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.valueCompat

/** A pCloud account, signed in through pCloud's OAuth page; the token does not expire. */
@Parcelize
class PCloudAccount(
    override val id: Long,
    override val customName: String?,
    val authority: PCloudAuthority,
    val token: String,
    val email: String
) : Storage() {
    constructor(
        id: Long?,
        customName: String?,
        authority: PCloudAuthority,
        token: String,
        email: String
    ) : this(id ?: Random.nextLong(), customName, authority, token, email)

    override val iconRes: Int
        @DrawableRes
        get() = R.drawable.cloud_icon_white_24dp

    override fun getDefaultName(context: Context): String =
        context.getString(R.string.storage_pcloud_default_name)

    override val description: String
        get() = email

    override val path: Path
        get() = authority.createPCloudRootPath()

    override fun createEditIntent(): Intent =
        CredentialGate.protect(
            EditPCloudAccountDialogActivity::class.createIntent()
                .putArgs(EditPCloudAccountDialogFragment.Args(this))
        )

    companion object {
        /** The access token of the account, for [me.zhanghai.android.files.provider.pcloud]. */
        fun findToken(authority: PCloudAuthority): String? {
            val account = Settings.STORAGES.valueCompat
                .firstOrNull { it is PCloudAccount && it.authority == authority }
                    as PCloudAccount? ?: return null
            CredentialGate.ensureUnlocked()
            return account.token
        }
    }
}
