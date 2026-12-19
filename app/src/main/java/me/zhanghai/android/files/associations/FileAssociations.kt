/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.associations

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.util.LruCache
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.app.defaultSharedPreferences
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.asMimeTypeOrNull
import me.zhanghai.android.files.navigation.BookmarkIcons
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.asFileName
import org.json.JSONArray
import org.json.JSONObject

/**
 * A rule for files with some extensions.
 *
 * @property icon an icon spec, see [BookmarkIcons] (plus `type:<MimeTypeIcon>`), or null for the built-in icon
 * @property mimeType the type to treat the files as, or null to keep the detected one
 * @property app the package of the app that opens them, or null to ask (Android decides)
 */
data class FileAssociation(
    val extensions: List<String>,
    val icon: String? = null,
    val mimeType: String? = null,
    val app: String? = null
)

/** Rules, set in Settings > File associations, that come before the built-in file type knowledge. */
object FileAssociations {
    private var cachedRaw: String? = null
    private var cachedList: List<FileAssociation> = emptyList()
    private var cachedMap: Map<String, FileAssociation> = emptyMap()

    private val iconCache = LruCache<String, Drawable.ConstantState>(64)

    private fun raw(): String =
        defaultSharedPreferences.getString(
            application.getString(R.string.pref_key_file_associations), null
        ) ?: application.getString(R.string.pref_default_value_file_associations)

    @Synchronized
    private fun refresh() {
        val raw = raw()
        if (raw == cachedRaw) {
            return
        }
        val list = parse(raw)
        val map = mutableMapOf<String, FileAssociation>()
        for (association in list) {
            for (extension in association.extensions) {
                map.putIfAbsent(extension, association)
            }
        }
        cachedList = list
        cachedMap = map
        cachedRaw = raw
        iconCache.evictAll()
    }

    fun all(): List<FileAssociation> {
        refresh()
        return cachedList
    }

    fun forExtension(extension: String): FileAssociation? {
        if (extension.isEmpty()) {
            return null
        }
        refresh()
        return cachedMap[extension.lowercase()]
    }

    fun forFileName(fileName: String): FileAssociation? =
        forExtension(fileName.asFileName().singleExtension)

    fun mimeTypeFor(extension: String): MimeType? =
        forExtension(extension)?.mimeType?.asMimeTypeOrNull()

    fun save(list: List<FileAssociation>) {
        Settings.FILE_ASSOCIATIONS.putValue(toJson(list))
    }

    /** Splits user input such as ".conf, *.ini cfg" into lower case extensions without dots. */
    fun parseExtensions(text: String): List<String> =
        text.split(Regex("[\\s,;]+"))
            .map { it.trim().removePrefix("*").removePrefix(".").lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun isValidMimeType(text: String): Boolean = text.asMimeTypeOrNull() != null

    // Icons

    /** The icon of the rule for a file name, or null if there is none and the built-in one applies. */
    fun iconFor(context: Context, fileName: String): Drawable? {
        val spec = forFileName(fileName)?.icon ?: return null
        return loadIcon(context, spec)
    }

    fun loadIcon(context: Context, spec: String): Drawable? {
        iconCache.get(spec)?.let { return it.newDrawable(context.resources) }
        val drawable = BookmarkIcons.load(context, spec) ?: return null
        drawable.constantState?.let { iconCache.put(spec, it) }
        return drawable
    }

    /** Whether any rule uses this icon spec. */
    fun usesIcon(spec: String): Boolean = all().any { it.icon == spec }

    // Opening

    /** Restricts the intent to the app of the rule for the extension, if it is installed and can handle it. */
    fun applyApp(context: Context, intent: Intent, extension: String) {
        val app = forExtension(extension)?.app ?: return
        val restricted = Intent(intent).setPackage(app)
        if (context.packageManager.resolveActivity(restricted, 0) != null) {
            intent.setPackage(app)
        }
    }

    // Storage

    private fun parse(raw: String): List<FileAssociation> =
        try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val json = array.getJSONObject(index)
                val extensionArray = json.optJSONArray("ext") ?: return@mapNotNull null
                val extensions = (0 until extensionArray.length())
                    .map { extensionArray.getString(it).lowercase() }
                    .filter { it.isNotEmpty() }
                if (extensions.isEmpty()) {
                    return@mapNotNull null
                }
                FileAssociation(
                    extensions,
                    json.optString("icon").ifEmpty { null },
                    json.optString("mime").ifEmpty { null },
                    json.optString("app").ifEmpty { null }
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }

    private fun toJson(list: List<FileAssociation>): String =
        JSONArray().apply {
            for (association in list) {
                put(
                    JSONObject().apply {
                        put("ext", JSONArray(association.extensions))
                        association.icon?.let { put("icon", it) }
                        association.mimeType?.let { put("mime", it) }
                        association.app?.let { put("app", it) }
                    }
                )
            }
        }.toString()
}
