/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.content.pm.PackageManager
import android.graphics.Typeface
import java.io.File
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * The fonts this device has: the named families of the system's font configuration, and the font
 * packages that Samsung and some other makers install. A font is identified by a string, either a
 * family name or `pkg:` followed by a package name.
 */
object FontCatalog {
    const val DEFAULT = "default"

    private const val PACKAGE_PREFIX = "pkg:"
    private const val FONT_PACKAGE_PREFIX = "com.monotype.android.font."

    class Entry(val id: String, val label: String)

    private class Files(
        var regular: String? = null,
        var bold: String? = null,
        var italic: String? = null,
        var boldItalic: String? = null
    )

    private val families: Map<String, Files> by lazy { readFamilies() }

    private val packages: Map<String, String> by lazy { readPackages() }

    /** The fonts to choose from, the default first. */
    val entries: List<Entry> by lazy {
        val entries = mutableListOf(Entry(DEFAULT, application.getString(R.string.settings_font_default)))
        entries += families.keys
            .filter { it != "sans-serif" && !it.startsWith("sec") }
            .map { Entry(it, prettify(it)) }
        entries += packages.entries.map { Entry(PACKAGE_PREFIX + it.key, it.value) }
        entries.sortedWith(compareBy({ it.id != DEFAULT }, { it.label.lowercase() }))
    }

    fun create(id: String, bold: Boolean, italic: Boolean): Typeface? {
        if (id.startsWith(PACKAGE_PREFIX)) {
            return createFromPackage(id.removePrefix(PACKAGE_PREFIX))
        }
        val files = families[id] ?: return null
        val names = listOf(
            when {
                bold && italic -> files.boldItalic
                bold -> files.bold
                italic -> files.italic
                else -> files.regular
            },
            files.regular
        )
        for (name in names.filterNotNull().distinct()) {
            val file = FONT_DIRECTORIES.map { File(it, name) }.firstOrNull { it.canRead() }
                ?: continue
            try {
                return Typeface.createFromFile(file)
            } catch (e: Exception) {
                // Try the next one.
            }
        }
        return null
    }

    private fun createFromPackage(packageName: String): Typeface? =
        try {
            val assets = application.packageManager.getResourcesForApplication(packageName).assets
            val name = assets.list("fonts")?.firstOrNull { it.endsWith(".ttf") || it.endsWith(".otf") }
                ?: return null
            Typeface.createFromAsset(assets, "fonts/$name")
        } catch (e: Exception) {
            null
        }

    private fun prettify(name: String): String =
        name.replace('-', ' ').replaceFirstChar { it.uppercase() }

    private val FONT_DIRECTORIES =
        listOf("/system/fonts", "/product/fonts", "/system_ext/fonts", "/vendor/fonts")

    private fun readFamilies(): Map<String, Files> {
        val families = linkedMapOf<String, Files>()
        for (path in listOf("/system/etc/fonts.xml", "/system/etc/font_fallback.xml")) {
            val file = File(path)
            if (!file.canRead()) {
                continue
            }
            try {
                file.inputStream().use { stream ->
                    val parser = XmlPullParserFactory.newInstance().newPullParser()
                    parser.setInput(stream, null)
                    var files: Files? = null
                    var weight = 400
                    var italic = false
                    var inFont = false
                    while (parser.next() != XmlPullParser.END_DOCUMENT) {
                        when (parser.eventType) {
                            XmlPullParser.START_TAG -> when (parser.name) {
                                "family" -> {
                                    val name = parser.getAttributeValue(null, "name")
                                    files = name?.let { families.getOrPut(it) { Files() } }
                                }
                                "font" -> {
                                    weight = parser.getAttributeValue(null, "weight")
                                        ?.toIntOrNull() ?: 400
                                    italic = parser.getAttributeValue(null, "style") == "italic"
                                    inFont = true
                                }
                            }
                            XmlPullParser.TEXT -> if (inFont && files != null) {
                                val name = parser.text.trim()
                                if (name.isNotEmpty()) {
                                    val bold = weight >= 600
                                    when {
                                        bold && italic -> files.boldItalic = files.boldItalic ?: name
                                        bold -> files.bold = files.bold ?: name
                                        italic -> files.italic = files.italic ?: name
                                        weight == 400 -> files.regular = files.regular ?: name
                                    }
                                }
                            }
                            XmlPullParser.END_TAG -> when (parser.name) {
                                "font" -> inFont = false
                                "family" -> files = null
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            if (families.isNotEmpty()) {
                break
            }
        }
        return families.filterValues { it.regular != null }
    }

    private fun readPackages(): Map<String, String> {
        val packageManager = application.packageManager
        val packages = linkedMapOf<String, String>()
        try {
            for (info in packageManager.getInstalledApplications(0)) {
                if (!info.packageName.startsWith(FONT_PACKAGE_PREFIX)) {
                    continue
                }
                val label = try {
                    packageManager.getApplicationLabel(info).toString()
                } catch (e: Exception) {
                    info.packageName.removePrefix(FONT_PACKAGE_PREFIX)
                }
                packages[info.packageName] = label
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return packages
    }
}
