/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile

/**
 * The remotes of rclone's config file, which the user makes with `rclone config` on a computer and
 * imports here. The file lives in the app's private no-backup folder, encrypted in rclone's own
 * format with a random password kept in the Keystore ([RcloneConfigKey]); rclone reads it through
 * `RCLONE_CONFIG_PASS` and saves its refreshed OAuth tokens encrypted too.
 */
object RcloneConfig {
    class Remote(val name: String, val type: String)

    private const val ENCRYPTED_MARKER = "RCLONE_ENCRYPT_V"

    fun readRemotes(): List<Remote> {
        val text = try {
            readText()
        } catch (e: IOException) {
            e.printStackTrace()
            return emptyList()
        }
        return parseSections(text).map { (name, block) ->
            val type = block.lineSequence().firstNotNullOfOrNull {
                val parts = it.split('=', limit = 2)
                if (parts.size == 2 && parts[0].trim() == "type") parts[1].trim() else null
            } ?: ""
            Remote(name, type)
        }
    }

    /** Whether the file on disk is encrypted (false for a missing file too). */
    fun isStoredEncrypted(): Boolean {
        val file = Rclone.configFile
        return file.isFile && try {
            RcloneConfigCrypto.isEncrypted(file.readText())
        } catch (e: IOException) {
            false
        }
    }

    /** The config as plain text; the file is encrypted ([RcloneConfigCrypto]), an old plain one is read as is. */
    @Synchronized
    @Throws(IOException::class)
    fun readText(): String {
        val file = Rclone.configFile
        if (!file.isFile) {
            return ""
        }
        val text = file.readText()
        return if (RcloneConfigCrypto.isEncrypted(text)) {
            String(RcloneConfigCrypto.decrypt(text, RcloneConfigKey.get()), Charsets.UTF_8)
        } else {
            text
        }
    }

    /** Encrypts [text] and replaces the config file with it, through a temporary file that is encrypted too. */
    @Synchronized
    @Throws(IOException::class)
    private fun writeEncrypted(text: String) {
        val file = Rclone.configFile
        file.parentFile!!.mkdirs()
        val encrypted = RcloneConfigCrypto.encrypt(text.toByteArray(Charsets.UTF_8), RcloneConfigKey.get())
        val temp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(temp).use {
            it.write(encrypted.toByteArray(Charsets.UTF_8))
            it.fd.sync()
        }
        if (!temp.renameTo(file)) {
            throw IOException("Could not write the rclone config")
        }
    }

    /**
     * Makes sure nothing readable is left on disk: an old plain config is encrypted and the plain
     * file overwritten with zeros before it is replaced; a leftover temporary file is finished or
     * wiped. Best effort, as flash storage may keep old blocks. [create] also makes an empty
     * encrypted config when there is none, so that rclone keeps saving it encrypted.
     */
    @Synchronized
    @Throws(IOException::class)
    fun protectFile(create: Boolean) {
        val file = Rclone.configFile
        val temp = File(file.parentFile, file.name + ".tmp")
        if (temp.isFile) {
            val tempText = temp.readText()
            val mainText = if (file.isFile) file.readText() else ""
            if (RcloneConfigCrypto.isEncrypted(tempText) && !RcloneConfigCrypto.isEncrypted(mainText) &&
                !looksLikeConfig(mainText)) {
                // A migration was interrupted after the plain file was wiped.
                if (temp.renameTo(file)) {
                    return
                }
            } else {
                wipe(temp)
            }
        }
        if (!file.isFile) {
            if (create) {
                writeEncrypted("")
            }
            return
        }
        val text = file.readText()
        if (RcloneConfigCrypto.isEncrypted(text)) {
            return
        }
        if (!looksLikeConfig(text)) {
            // Empty or zeros: nothing worth keeping.
            if (create) writeEncrypted("")
            return
        }
        val encrypted = RcloneConfigCrypto.encrypt(text.toByteArray(Charsets.UTF_8), RcloneConfigKey.get())
        FileOutputStream(temp).use {
            it.write(encrypted.toByteArray(Charsets.UTF_8))
            it.fd.sync()
        }
        // The encrypted copy is on disk, so the plain file can go.
        overwriteWithZeros(file)
        if (!temp.renameTo(file)) {
            throw IOException("Could not replace the rclone config by its encrypted copy")
        }
    }

    private fun looksLikeConfig(text: String): Boolean =
        text.lineSequence().any { it.trim().startsWith("[") && it.trim().endsWith("]") }

    private fun overwriteWithZeros(file: File) {
        try {
            RandomAccessFile(file, "rw").use {
                val zeros = ByteArray(8192)
                var left = it.length()
                it.seek(0)
                while (left > 0) {
                    val n = minOf(left, zeros.size.toLong()).toInt()
                    it.write(zeros, 0, n)
                    left -= n
                }
                it.fd.sync()
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    private fun wipe(file: File) {
        overwriteWithZeros(file)
        file.delete()
    }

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
        writeEncrypted(text)
        Rclone.reloadConfig()
    }

    fun exists(name: String): Boolean = readRemotes().any { it.name == name }

    /** The same rule as the wizard: what rclone accepts as a remote name, minus spaces. */
    fun isValidName(name: String): Boolean =
        name.isNotEmpty() && !name.startsWith("-") && name.all { it.isLetterOrDigit() || it in "._-+" }

    /** [base] if free, else [base] with -2, -3... */
    fun uniqueName(base: String): String {
        val taken = readRemotes().map { it.name }.toSet()
        if (base !in taken) {
            return base
        }
        var n = 2
        while ("$base-$n" in taken) {
            n++
        }
        return "$base-$n"
    }

    /** Whether the remote has stored a sign-in (an OAuth `token`). */
    fun hasToken(name: String): Boolean =
        parseSections(readText())[name]?.lineSequence()
            ?.any { it.substringBefore('=').trim() == "token" && it.contains('=') } ?: false

    /** Removes the remote and with it its tokens and passwords. */
    fun delete(name: String) {
        val sections = LinkedHashMap(parseSections(readText()))
        if (sections.remove(name) == null) {
            return
        }
        writeText(sections.values.joinToString("\n") { it.trimEnd() + "\n" })
    }

    /**
     * Copies the remote [name] as [newName]. With [withoutToken] the sign-in is left out, so that
     * the copy has to be signed in again (for another account); otherwise it shares the account.
     */
    fun duplicate(name: String, newName: String, withoutToken: Boolean) {
        val sections = LinkedHashMap(parseSections(readText()))
        val block = sections[name] ?: throw IOException("No remote called $name")
        if (newName in sections) {
            throw IOException("There is already a remote called $newName")
        }
        val copy = block.lines().filterNot {
            withoutToken && it.contains('=') && it.substringBefore('=').trim() == "token"
        }.let {
            // The header is the first line.
            listOf("[$newName]") + it.drop(1)
        }.joinToString("\n")
        sections[newName] = copy
        writeText(sections.values.joinToString("\n") { it.trimEnd() + "\n" })
    }

    /** Adds the remotes of [text] to the config, replacing those of the same name. */
    fun import(text: String): Int {
        if (text.contains(ENCRYPTED_MARKER)) {
            throw IOException("This rclone.conf is encrypted; remove its password first")
        }
        val imported = parseSections(text)
        if (imported.isEmpty()) {
            throw IOException("No remotes found in this file")
        }
        val merged = LinkedHashMap<String, String>()
        merged += parseSections(readText())
        merged += imported
        writeEncrypted(merged.values.joinToString("\n") { it.trimEnd() + "\n" })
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
