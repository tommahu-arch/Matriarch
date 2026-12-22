/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.trash

import me.zhanghai.android.files.compat.pathCompat
import me.zhanghai.android.files.provider.common.createDirectories
import me.zhanghai.android.files.provider.common.delete
import me.zhanghai.android.files.provider.common.moveTo
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.storage.StorageVolumeListLiveData
import me.zhanghai.android.files.util.isMounted
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java8.nio.file.FileVisitResult
import java8.nio.file.Files
import java8.nio.file.LinkOption
import java8.nio.file.Path
import java8.nio.file.Paths
import java8.nio.file.SimpleFileVisitor
import java8.nio.file.StandardCopyOption
import java8.nio.file.attribute.BasicFileAttributes
import java.util.Random

/**
 * Matriarch's own trash: Android has none for general files. Each storage volume gets a hidden
 * directory, `.matriarch-trash`, so that moving a file in is a rename (instant, no extra space).
 *
 * Layout: `<volume>/.matriarch-trash/<id>/<name>` holds the item and `<id>.json` says where it came
 * from and when it was deleted. The JSON is written first and removed first, so an entry without
 * its data is never listed.
 */
object Trash {
    const val DIRECTORY_NAME = ".matriarch-trash"

    private const val KEY_PATH = "path"
    private const val KEY_NAME = "name"
    private const val KEY_TIME = "time"
    private const val KEY_DIRECTORY = "dir"
    private const val KEY_SIZE = "size"

    class Entry(
        val id: String,
        /** Where the item was before it was deleted. */
        val originalPath: String,
        val name: String,
        val deletedAt: Long,
        val isDirectory: Boolean,
        /** In bytes, -1 for a folder. */
        val size: Long,
        val trashDirectory: File
    ) {
        val itemDirectory: File
            get() = File(trashDirectory, id)

        val data: File
            get() = File(itemDirectory, name)

        val infoFile: File
            get() = File(trashDirectory, "$id.json")
    }

    private val volumeRoots: List<File>
        get() =
            StorageVolumeListLiveData.value.orEmpty()
                .filter { it.isMounted }
                .map { File(it.pathCompat) }

    /** The trash directory for the volume [path] is on, or null if [path] can't be trashed. */
    fun trashDirectoryFor(path: Path): File? {
        if (!path.isLinuxPath) {
            return null
        }
        val pathString = path.toString()
        val root = volumeRoots.filter { pathString.startsWith(it.path + "/") }
            .maxByOrNull { it.path.length } ?: return null
        val trash = File(root, DIRECTORY_NAME)
        // Already in the trash, or something that contains it.
        if (pathString == trash.path || pathString.startsWith(trash.path + "/") ||
            trash.path.startsWith("$pathString/")) {
            return null
        }
        return trash
    }

    fun canTrash(path: Path): Boolean = trashDirectoryFor(path) != null

    @Throws(IOException::class)
    fun moveToTrash(path: Path): String {
        val trash = trashDirectoryFor(path) ?: throw IOException("Cannot move $path to the trash")
        Paths.get(trash.path).createDirectories()
        // Keeps the gallery from listing what is in the trash.
        runCatching { File(trash, ".nomedia").createNewFile() }
        val id = newId()
        val name = path.fileName.toString()
        val itemDirectory = File(trash, id)
        Paths.get(itemDirectory.path).createDirectories()
        val isDirectory = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
        val info = JSONObject()
            .put(KEY_PATH, path.toString())
            .put(KEY_NAME, name)
            .put(KEY_TIME, System.currentTimeMillis())
            .put(KEY_DIRECTORY, isDirectory)
            .put(KEY_SIZE, if (isDirectory) -1L else runCatching { Files.size(path) }.getOrDefault(-1L))
        val infoFile = File(trash, "$id.json")
        infoFile.writeText(info.toString())
        try {
            path.moveTo(
                Paths.get(itemDirectory.path, name),
                LinkOption.NOFOLLOW_LINKS, StandardCopyOption.ATOMIC_MOVE
            )
        } catch (e: IOException) {
            infoFile.delete()
            itemDirectory.delete()
            throw e
        }
        return id
    }

    private fun newId(): String =
        java.lang.Long.toString(System.currentTimeMillis(), 36) +
            java.lang.Integer.toString(Random().nextInt(36 * 36 * 36 * 36), 36)

    /** Everything in the trash of every mounted volume, newest first. */
    fun entries(): List<Entry> =
        volumeRoots.map { File(it, DIRECTORY_NAME) }
            .filter { it.isDirectory }
            .flatMap { trash ->
                trash.listFiles { file -> file.name.endsWith(".json") }.orEmpty()
                    .mapNotNull { readEntry(trash, it) }
            }
            .sortedByDescending { it.deletedAt }

    private fun readEntry(trash: File, infoFile: File): Entry? =
        try {
            val info = JSONObject(infoFile.readText())
            val entry = Entry(
                infoFile.name.removeSuffix(".json"), info.getString(KEY_PATH),
                info.getString(KEY_NAME), info.getLong(KEY_TIME), info.optBoolean(KEY_DIRECTORY),
                info.optLong(KEY_SIZE, -1), trash
            )
            if (Files.exists(Paths.get(entry.data.path), LinkOption.NOFOLLOW_LINKS)) entry else null
        } catch (e: Exception) {
            null
        }

    /** Puts the item back where it was; never overwrites, so a taken name gets " (1)" and so on. */
    @Throws(IOException::class)
    fun restore(entry: Entry): File {
        val parent = File(entry.originalPath).parentFile ?: throw IOException(entry.originalPath)
        Paths.get(parent.path).createDirectories()
        var target = File(parent, entry.name)
        var index = 1
        while (Files.exists(Paths.get(target.path), LinkOption.NOFOLLOW_LINKS)) {
            val dot = entry.name.lastIndexOf('.')
            val newName = if (dot > 0 && !entry.isDirectory) {
                "${entry.name.substring(0, dot)} ($index)${entry.name.substring(dot)}"
            } else {
                "${entry.name} ($index)"
            }
            target = File(parent, newName)
            index++
        }
        Paths.get(entry.data.path).moveTo(
            Paths.get(target.path), LinkOption.NOFOLLOW_LINKS, StandardCopyOption.ATOMIC_MOVE
        )
        entry.infoFile.delete()
        entry.itemDirectory.delete()
        return target
    }

    /** The paths to delete for good, the JSON first so that the entry disappears at once. */
    fun pathsToDelete(entries: List<Entry>): List<Path> =
        entries.flatMap {
            listOf(Paths.get(it.infoFile.path), Paths.get(it.itemDirectory.path))
        }

    /** Deletes right away, on the calling thread. Symbolic links are not followed. */
    fun deleteNow(entry: Entry) {
        entry.infoFile.delete()
        deleteTree(Paths.get(entry.itemDirectory.path))
    }

    private fun deleteTree(root: Path) {
        try {
            Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                    runCatching { file.delete() }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exception: IOException): FileVisitResult =
                    FileVisitResult.CONTINUE

                override fun postVisitDirectory(
                    directory: Path,
                    exception: IOException?
                ): FileVisitResult {
                    runCatching { directory.delete() }
                    return FileVisitResult.CONTINUE
                }
            })
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    /** Deletes what has been in the trash for more than [days] days; 0 or less means never. */
    fun purgeExpired(days: Int) {
        if (days <= 0) {
            return
        }
        val limit = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        for (entry in entries()) {
            if (entry.deletedAt < limit) {
                deleteNow(entry)
            }
        }
    }
}
