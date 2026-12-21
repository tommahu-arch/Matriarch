/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.app.Dialog
import android.content.DialogInterface
import android.os.Build
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.asExternalStorageUri
import me.zhanghai.android.files.provider.document.resolver.ExternalStorageProviderHacks
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.finish
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.startActivitySafe

private class StorageType(
    @StringRes val title: Int,
    @DrawableRes val icon: Int,
    val intent: Intent
) {
    // The adapter shows the title itself.
    override fun toString(): String = ""
}

class AddStorageDialogFragment : AppCompatDialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(R.string.storage_add_storage_title)
            .apply {
                val adapter = object : ArrayAdapter<StorageType>(
                    context, com.google.android.material.R.layout.mtrl_alert_select_dialog_item,
                    android.R.id.text1, STORAGE_TYPES
                ) {
                    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                        val view = super.getView(position, convertView, parent) as TextView
                        val type = getItem(position)!!
                        view.text = context.getString(type.title)
                        view.setCompoundDrawablesRelativeWithIntrinsicBounds(type.icon, 0, 0, 0)
                        view.compoundDrawablePadding =
                            (16 * context.resources.displayMetrics.density).toInt()
                        return view
                    }
                }
                setAdapter(adapter) { _, which ->
                    startActivitySafe(STORAGE_TYPES[which].intent)
                    finish()
                }
            }
            .create()

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)

        finish()
    }

    companion object {
        private val STORAGE_TYPES = listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                StorageType(
                    R.string.storage_add_storage_android_data,
                    R.drawable.add_storage_android_icon_control_normal_24dp,
                    AddExternalStorageShortcutActivity::class.createIntent().putArgs(
                        AddExternalStorageShortcutFragment.Args(
                            R.string.storage_add_storage_android_data,
                            ExternalStorageProviderHacks.DOCUMENT_URI_ANDROID_DATA
                                .asExternalStorageUri()
                        )
                    )
                )
            } else null,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                StorageType(
                    R.string.storage_add_storage_android_obb,
                    R.drawable.add_storage_android_icon_control_normal_24dp,
                    AddExternalStorageShortcutActivity::class.createIntent().putArgs(
                        AddExternalStorageShortcutFragment.Args(
                            R.string.storage_add_storage_android_obb,
                            ExternalStorageProviderHacks.DOCUMENT_URI_ANDROID_OBB
                                .asExternalStorageUri()
                        )
                    )
                )
            } else null,
            StorageType(
                R.string.storage_add_storage_document_tree,
                R.drawable.add_storage_sd_storage_icon_control_normal_24dp,
                AddDocumentTreeActivity::class.createIntent()
            ),
            StorageType(
                R.string.storage_add_storage_pcloud,
                R.drawable.add_storage_cloud_icon_control_normal_24dp,
                PCloudSignInActivity::class.createIntent()
            ),
            StorageType(
                R.string.storage_add_storage_rclone,
                R.drawable.add_storage_cloud_icon_control_normal_24dp,
                AddRcloneRemoteDialogActivity::class.createIntent()
            ),
            StorageType(
                R.string.storage_add_storage_ftp_server,
                R.drawable.add_storage_folder_shared_icon_control_normal_24dp,
                EditFtpServerActivity::class.createIntent().putArgs(EditFtpServerFragment.Args())
            ),
            StorageType(
                R.string.storage_add_storage_sftp_server,
                R.drawable.add_storage_lock_icon_control_normal_24dp,
                EditSftpServerActivity::class.createIntent().putArgs(EditSftpServerFragment.Args())
            ),
            StorageType(
                R.string.storage_add_storage_smb_server,
                R.drawable.add_storage_lan_icon_control_normal_24dp,
                AddLanSmbServerActivity::class.createIntent()
            ),
            StorageType(
                R.string.storage_add_storage_webdav_server,
                R.drawable.add_storage_language_icon_control_normal_24dp,
                EditWebDavServerActivity::class.createIntent()
                    .putArgs(EditWebDavServerFragment.Args())
            ),
        )
    }
}
