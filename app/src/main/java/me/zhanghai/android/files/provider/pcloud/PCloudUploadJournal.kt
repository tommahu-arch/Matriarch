/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/**
 * The uploads to pCloud that are in their second phase: the data is complete in a temporary file
 * and is being sent. If the process is killed meanwhile the entry stays, and the next start offers
 * to send the file again (pCloud has no documented way to continue a partial upload, so it is
 * sent whole, but phase 1 and the source are not needed any more). One line per entry, tab
 * separated, text fields URL-encoded, in `journal.txt` next to the temporary files.
 */
class PCloudUploadJournal(private val directory: File) {
    class Entry(
        val id: String,
        val tempName: String,
        val uri: String,
        val name: String,
        val size: Long,
        val sha1: String,
        val createdMillis: Long
    )

    private val file: File
        get() = File(directory, FILE_NAME)

    @Synchronized
    fun begin(tempName: String, uri: String, name: String, size: Long, sha1: String): String {
        val id = UUID.randomUUID().toString()
        write(read() + Entry(id, tempName, uri, name, size, sha1, System.currentTimeMillis()))
        return id
    }

    @Synchronized
    fun remove(id: String) {
        val entries = read()
        if (entries.any { it.id == id }) {
            write(entries.filter { it.id != id })
        }
    }

    @Synchronized
    fun entries(): List<Entry> = read()

    /**
     * The entries whose temporary file is still there, whole and not older than [maxAgeMillis].
     * The others are forgotten and their files [wipe]d: a cleartext copy is not kept for ever.
     */
    @Synchronized
    fun validEntries(maxAgeMillis: Long, now: Long, wipe: (File) -> Unit): List<Entry> {
        val all = read()
        val valid = all.filter {
            val temp = File(directory, it.tempName)
            temp.isFile && temp.length() == it.size && now - it.createdMillis <= maxAgeMillis
        }
        if (valid.size != all.size) {
            for (entry in all - valid.toSet()) {
                File(directory, entry.tempName).takeIf { it.exists() }?.let(wipe)
            }
            write(valid)
        }
        return valid
    }

    private fun read(): List<Entry> {
        val file = file
        if (!file.isFile) {
            return emptyList()
        }
        return file.readLines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 7) {
                return@mapNotNull null
            }
            try {
                Entry(
                    parts[0], decode(parts[1]), decode(parts[2]), decode(parts[3]),
                    parts[4].toLong(), parts[5], parts[6].toLong()
                )
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun write(entries: List<Entry>) {
        val file = file
        if (entries.isEmpty()) {
            file.delete()
            return
        }
        directory.mkdirs()
        val temp = File(directory, "$FILE_NAME.tmp")
        FileOutputStream(temp).use {
            it.write(
                entries.joinToString("") { e ->
                    listOf(
                        e.id, encode(e.tempName), encode(e.uri), encode(e.name), e.size.toString(),
                        e.sha1, e.createdMillis.toString()
                    ).joinToString("\t") + "\n"
                }.toByteArray()
            )
            it.fd.sync()
        }
        check(temp.renameTo(file)) { "Cannot save the upload journal" }
    }

    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")

    private fun decode(text: String) = URLDecoder.decode(text, "UTF-8")

    companion object {
        const val FILE_NAME = "journal.txt"
        const val MAX_AGE_MILLIS = 7L * 24 * 60 * 60 * 1000

        val default: PCloudUploadJournal by lazy { PCloudUploadJournal(PCloudTempFiles.directory) }
    }
}
