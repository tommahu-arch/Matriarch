/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.LruCache
import android.util.Xml
import androidx.annotation.DrawableRes
import androidx.core.content.res.ResourcesCompat
import com.caverock.androidsvg.SVG
import me.zhanghai.android.files.R
import me.zhanghai.android.files.associations.FileAssociations
import me.zhanghai.android.files.file.MimeTypeIcon
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.Random

/**
 * Icons of bookmarks, stored as a string:
 * - `res:<key>`: one of the icons built into the app ([builtIn]).
 * - `pack:<package>/<drawable>`: a drawable of an installed icon pack (ADW, Nova, Apex, GO).
 * - `file:<name>`: a PNG or SVG file copied into the app's private storage.
 * - `type:<name>`: the built-in icon of a file type ([MimeTypeIcon]), only for file associations.
 *
 * Only built-in icons take the theme's icon colour; the others are drawn as they are.
 */
object BookmarkIcons {
    class Entry(val key: String, @DrawableRes val iconRes: Int)

    val builtIn: List<Entry> = listOf(
        Entry("directory", R.drawable.directory_icon_white_24dp),
        Entry("camera", R.drawable.camera_icon_white_24dp),
        Entry("image", R.drawable.image_icon_white_24dp),
        Entry("video", R.drawable.video_icon_white_24dp),
        Entry("audio", R.drawable.audio_icon_white_24dp),
        Entry("download", R.drawable.download_icon_white_24dp),
        Entry("document", R.drawable.document_icon_white_24dp),
        Entry("text_file", R.drawable.text_file_icon_white_24dp),
        Entry("file", R.drawable.file_icon_white_24dp),
        Entry("screenshot", R.drawable.screenshot_icon_white_24dp),
        Entry("alarm", R.drawable.alarm_icon_white_24dp),
        Entry("notification", R.drawable.notification_icon_white_24dp),
        Entry("podcast", R.drawable.podcast_icon_white_24dp),
        Entry("ringtone", R.drawable.ringtone_icon_white_24dp),
        Entry("phone", R.drawable.phone_icon_white_24dp),
        Entry("sd_card", R.drawable.sd_card_icon_white_24dp),
        Entry("device", R.drawable.device_icon_white_24dp),
        Entry("computer", R.drawable.computer_icon_white_24dp),
        Entry("root", R.drawable.root_directory_icon_white_24dp),
        Entry("shared", R.drawable.shared_directory_icon_white_24dp),
        Entry("person", R.drawable.person_icon_white_24dp),
        Entry("lock", R.drawable.lock_icon_white_24dp),
        Entry("settings", R.drawable.settings_icon_white_24dp),
        Entry("information", R.drawable.information_icon_white_24dp),
        Entry("github", R.drawable.github_icon_white_24dp),
        Entry("twitter", R.drawable.twitter_icon_white_24dp),
        Entry("qq", R.drawable.qq_icon_white_24dp),
        Entry("tim", R.drawable.tim_icon_white_24dp),
        Entry("wechat", R.drawable.wechat_icon_white_24dp)
    )

    /** Marks a bookmark that is only a divider line in the drawer; its path is unused. */
    const val SEPARATOR = "separator"

    fun builtInSpec(@DrawableRes iconRes: Int): String? =
        builtIn.firstOrNull { it.iconRes == iconRes }?.let { "res:${it.key}" }

    fun isTinted(spec: String?): Boolean = spec == null || spec.startsWith("res:")

    fun fileTypeSpec(icon: MimeTypeIcon): String = "type:${icon.name}"

    private val fileCache = LruCache<String, Bitmap>(64)

    /** Loads the icon, or returns null if it cannot be read (the caller then uses a default). */
    fun load(context: Context, spec: String?): Drawable? {
        spec ?: return null
        return try {
            when {
                spec.startsWith("res:") -> {
                    val key = spec.removePrefix("res:")
                    builtIn.firstOrNull { it.key == key }
                        ?.let { ResourcesCompat.getDrawable(context.resources, it.iconRes, context.theme) }
                }
                spec.startsWith("type:") -> {
                    val icon = MimeTypeIcon.valueOf(spec.removePrefix("type:"))
                    ResourcesCompat.getDrawable(context.resources, icon.resourceId, context.theme)
                }
                spec.startsWith("pack:") -> {
                    val (packageName, name) = spec.removePrefix("pack:").split('/', limit = 2)
                    loadPackDrawable(context, packageName, name)
                }
                spec.startsWith("file:") -> {
                    val name = spec.removePrefix("file:")
                    val bitmap = fileCache.get(name) ?: decodeFile(File(iconDirectory(context), name))
                        ?.also { fileCache.put(name, it) }
                    bitmap?.let { BitmapDrawable(context.resources, it) }
                }
                else -> null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // Icon packs

    class Pack(val packageName: String, val label: String)

    private val packActions = listOf(
        "org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.anddoes.launcher.THEME",
        "com.gau.go.launcherex.theme", "fr.neamar.kiss.THEME"
    )

    fun findPacks(context: Context): List<Pack> {
        val packageManager = context.packageManager
        return packActions
            .flatMap { packageManager.queryIntentActivities(Intent(it), 0) }
            .map { it.activityInfo.packageName }
            .distinct()
            .map { Pack(it, packageManager.getApplicationInfo(it, 0).loadLabel(packageManager).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    /** The drawable names an icon pack offers, from its drawable.xml, else from its appfilter.xml. */
    fun listPackDrawables(context: Context, packageName: String): List<String> {
        for (xmlName in listOf("drawable", "appfilter")) {
            val names = sortedSetOf<String>()
            val parser = openPackXml(context, packageName, xmlName) ?: continue
            try {
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType == XmlPullParser.START_TAG && parser.name == "item") {
                        parser.getAttributeValue(null, "drawable")?.let { names.add(it) }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            if (names.isNotEmpty()) {
                return names.toList()
            }
        }
        return emptyList()
    }

    private fun openPackXml(context: Context, packageName: String, name: String): XmlPullParser? =
        try {
            val resources = context.packageManager.getResourcesForApplication(packageName)
            val id = resources.getIdentifier(name, "xml", packageName)
            if (id != 0) {
                resources.getXml(id)
            } else {
                Xml.newPullParser().apply { setInput(resources.assets.open("$name.xml"), null) }
            }
        } catch (e: Exception) {
            null
        }

    fun loadPackDrawable(context: Context, packageName: String, name: String): Drawable? {
        val resources = context.packageManager.getResourcesForApplication(packageName)
        val id = resources.getIdentifier(name, "drawable", packageName)
        if (id == 0) {
            return null
        }
        return ResourcesCompat.getDrawable(resources, id, null)
    }

    // Files

    private fun iconDirectory(context: Context): File = File(context.filesDir, "bookmark_icons")

    /** Copies a PNG, SVG or other image into the app's storage. Returns the spec, or null if it isn't readable. */
    fun importFile(context: Context, uri: Uri): String? {
        val resolver = context.contentResolver
        val isSvg = resolver.getType(uri)?.contains("svg") == true ||
            uri.lastPathSegment?.endsWith(".svg", ignoreCase = true) == true
        val directory = iconDirectory(context).apply { mkdirs() }
        val name = "${java.lang.Long.toHexString(Random().nextLong())}.${if (isSvg) "svg" else "png"}"
        val file = File(directory, name)
        try {
            resolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
            if (decodeFile(file) == null) {
                file.delete()
                return null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            file.delete()
            return null
        }
        return "file:$name"
    }

    private const val FILE_ICON_SIZE = 192

    private fun decodeFile(file: File): Bitmap? {
        if (!file.isFile) {
            return null
        }
        if (file.name.endsWith(".svg")) {
            val svg = file.inputStream().use { SVG.getFromInputStream(it as InputStream) }
            if (svg.documentViewBox == null) {
                svg.setDocumentViewBox(0f, 0f, svg.documentWidth, svg.documentHeight)
            }
            svg.documentWidth = FILE_ICON_SIZE.toFloat()
            svg.documentHeight = FILE_ICON_SIZE.toFloat()
            val bitmap = Bitmap.createBitmap(FILE_ICON_SIZE, FILE_ICON_SIZE, Bitmap.Config.ARGB_8888)
            svg.renderToCanvas(Canvas(bitmap))
            return bitmap
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        var sample = 1
        while (options.outWidth / (sample * 2) >= FILE_ICON_SIZE) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Deletes the copied file of a spec once no bookmark or file association uses it. */
    fun release(context: Context, spec: String?, exceptId: Long) {
        if (spec == null || !spec.startsWith("file:")) {
            return
        }
        val stillUsed = Settings.BOOKMARK_ICONS.valueCompat.any { (id, other) -> id != exceptId && other == spec } ||
            FileAssociations.usesIcon(spec)
        if (!stillUsed) {
            val name = spec.removePrefix("file:")
            File(iconDirectory(context), name).delete()
            fileCache.remove(name)
        }
    }
}
