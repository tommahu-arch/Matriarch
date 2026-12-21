/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import java.io.File
import java.io.IOException

/**
 * The remotes of rclone's config file, which the user makes with `rclone config` on a computer and
 * imports here. The file lives in the app's private no-backup folder, not encrypted (rclone keeps
 * its OAuth tokens there and rewrites them when they are refreshed).
 */
object RcloneConfig {
    class Remote(val name: String, val type: String)

    private const val ENCRYPTED_MARKER = "RCLONE_ENCRYPT_V"

    fun readRemotes(): List<Remote> {
        val file = Rclone.configFile
        if (!file.isFile) {
            return emptyList()
        }
        return parseSections(file.readText()).map { (name, block) ->
            val type = block.lineSequence().firstNotNullOfOrNull {
                val parts = it.split('=', limit = 2)
                if (parts.size == 2 && parts[0].trim() == "type") parts[1].trim() else null
            } ?: ""
            Remote(name, type)
        }
    }

    fun readText(): String = Rclone.configFile.takeIf { it.isFile }?.readText() ?: ""

    /** Why [text] cannot be a config file, or null; checks what rclone would trip over. */
    fun validate(text: String): String? {
        if (text.contains(ENCRYPTED_MARKER)) {
            return "An encrypted rclone.conf cannot be used; remove its password first"
        }
        var inSection = false
        text.lines().forEachIndexed { index, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) {
                return@forEachIndexed
            }
            if (trimmed.startsWith("[")) {
                if (!trimmed.endsWith("]")) {
                    return "Line ${index + 1}: the remote name is not closed by ]"
                }
                inSection = true
            } else if (!inSection) {
                return "Line ${index + 1}: this is outside any remote"
            } else if (!trimmed.contains('=')) {
                return "Line ${index + 1}: expected key = value"
            }
        }
        val names = mutableSetOf<String>()
        for ((name, block) in parseSections(text)) {
            if (name.isBlank()) {
                return "A remote has no name"
            }
            val type = block.lineSequence().firstNotNullOfOrNull {
                val parts = it.split('=', limit = 2)
                if (parts.size == 2 && parts[0].trim() == "type") parts[1].trim() else null
            }
            if (type.isNullOrEmpty()) {
                return "The remote [$name] has no type"
            }
            names += name
        }
        // The same header twice is silently merged by the parser, so count the lines.
        val headers = text.lines().map { it.trim() }.filter { it.startsWith("[") && it.endsWith("]") }
        if (headers.size != headers.toSet().size) {
            return "Two remotes have the same name"
        }
        return null
    }

    /** Replaces the whole file by [text] (checked by [validate] first), as the editor saves it. */
    fun writeText(text: String) {
        validate(text)?.let { throw IOException(it) }
        val file = Rclone.configFile
        file.parentFile!!.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(text)
        if (!temp.renameTo(file)) {
            throw IOException("Could not write the rclone config")
        }
        Rclone.reloadConfig()
    }

    fun exists(name: String): Boolean = readRemotes().any { it.name == name }

    /** Adds the remotes of [text] to the config, replacing those of the same name. */
    fun import(text: String): Int {
        if (text.contains(ENCRYPTED_MARKER)) {
            throw IOException("This rclone.conf is encrypted; remove its password first")
        }
        val imported = parseSections(text)
        if (imported.isEmpty()) {
            throw IOException("No remotes found in this file")
        }
        val file = Rclone.configFile
        file.parentFile!!.mkdirs()
        val merged = LinkedHashMap<String, String>()
        if (file.isFile) {
            merged += parseSections(file.readText())
        }
        merged += imported
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(merged.values.joinToString("\n") { it.trimEnd() + "\n" })
        if (!temp.renameTo(file)) {
            throw IOException("Could not write the rclone config")
        }
        Rclone.reloadConfig()
        return imported.size
    }

    /** Section name to its text, header line included; text before the first header is dropped. */
    private fun parseSections(text: String): Map<String, String> {
        val sections = LinkedHashMap<String, StringBuilder>()
        var current: StringBuilder? = null
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length > 2) {
                current = StringBuilder().also { sections[trimmed.substring(1, trimmed.length - 1)] = it }
            }
            current?.append(line)?.append('\n')
        }
        return sections.mapValues { it.value.toString() }
    }
}
