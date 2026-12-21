/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.associations

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import java8.nio.file.Path
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.MimeTypeIcon
import me.zhanghai.android.files.file.icon
import me.zhanghai.android.files.file.fileProviderUri
import me.zhanghai.android.files.provider.common.newInputStream
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.createEditIntent
import me.zhanghai.android.files.util.createViewIntent
import me.zhanghai.android.files.util.valueCompat

/**
 * The text editor of Settings > Behavior > Text editor (owner request 2026-12-20). The setting holds a package name, or
 * is empty for "automatic": the first of [KNOWN] that is installed (QuickEdit first), else none, and then Android
 * decides. A chosen app that has been uninstalled is ignored in the same way.
 */
object TextEditor {
    /** Text editors that become the default when found, in order of preference (QuickEdit Pro, QuickEdit). */
    val KNOWN = listOf("com.rhmsoft.edit.pro", "com.rhmsoft.edit")

    private const val SNIFF_SIZE = 8192

    fun isInstalled(context: Context, packageName: String): Boolean =
        try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

    /** The package that opens text files, or null if none is chosen or found. */
    fun effective(context: Context): String? {
        val chosen = Settings.TEXT_EDITOR.valueCompat
        if (chosen.isNotEmpty() && isInstalled(context, chosen)) {
            return chosen
        }
        return KNOWN.firstOrNull { isInstalled(context, it) }
    }

    /**
     * Whether the menu offers "Edit" for the file: a regular file of a text-like type, or of no known type (it may be
     * text; the content is not read for every row of the list).
     */
    fun isEditable(file: FileItem): Boolean {
        if (!file.attributes.isRegularFile) {
            return false
        }
        val mimeType = file.mimeType
        return mimeType == MimeType.GENERIC || mimeType.type == "text" ||
            when (mimeType.icon) {
                MimeTypeIcon.TEXT, MimeTypeIcon.CODE, MimeTypeIcon.CONFIG, MimeTypeIcon.SUBTITLE -> true
                else -> false
            }
    }

    /** The intent that edits (or, [edit] false, views) the file as text in the text editor, if there is one. */
    fun intentFor(context: Context, path: Path, edit: Boolean): Intent {
        val uri = path.fileProviderUri
        val editor = effective(context)
        if (editor != null) {
            val candidates = if (edit) {
                listOf(uri.createEditIntent(MimeType.TEXT_PLAIN), viewIntent(uri))
            } else {
                listOf(viewIntent(uri))
            }
            for (intent in candidates) {
                intent.setPackage(editor)
                if (context.packageManager.resolveActivity(intent, 0) != null) {
                    return intent
                }
                intent.setPackage(null)
            }
        }
        return if (edit) uri.createEditIntent(MimeType.TEXT_PLAIN) else viewIntent(uri)
    }

    private fun viewIntent(uri: Uri): Intent =
        uri.createViewIntent(MimeType.TEXT_PLAIN)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

    /**
     * Whether the start of the file looks like text: no NUL bytes (unless it starts with a UTF-16 byte order mark) and
     * hardly any other control characters. Reads at most 8 KiB, so call it off the main thread.
     */
    fun looksLikeText(path: Path): Boolean {
        val buffer = ByteArray(SNIFF_SIZE)
        var length = 0
        path.newInputStream().use { input ->
            while (length < buffer.size) {
                val read = input.read(buffer, length, buffer.size - length)
                if (read < 0) {
                    break
                }
                length += read
            }
        }
        if (length == 0) {
            return true
        }
        val first = buffer[0].toInt() and 0xFF
        val second = if (length > 1) buffer[1].toInt() and 0xFF else 0
        if (length > 1 && (first == 0xFF && second == 0xFE || first == 0xFE && second == 0xFF)) {
            return true
        }
        var controls = 0
        for (index in 0 until length) {
            val byte = buffer[index].toInt() and 0xFF
            if (byte == 0) {
                return false
            }
            // Tab, line feed, form feed, carriage return and escape are common in text.
            if ((byte < 0x20 && byte != 0x09 && byte != 0x0A && byte != 0x0C && byte != 0x0D && byte != 0x1B)
                || byte == 0x7F) {
                controls++
            }
        }
        return controls * 50 <= length
    }

    /** The apps that can open a text file, for the picker in the settings. */
    fun candidates(context: Context): List<String> {
        val packageManager = context.packageManager
        val uris = listOf(
            Uri.parse("content://sample/sample.txt"), Uri.fromFile(java.io.File("/sample/sample.txt"))
        )
        val intents = uris.flatMap {
            listOf(
                Intent(Intent.ACTION_VIEW).setDataAndType(it, "text/plain"),
                Intent(Intent.ACTION_EDIT).setDataAndType(it, "text/plain")
            )
        }
        return (intents.flatMap { packageManager.queryIntentActivities(it, 0) }
            .map { it.activityInfo.packageName } + KNOWN.filter { isInstalled(context, it) })
            .distinct()
            .filter { it != context.packageName }
    }
}
