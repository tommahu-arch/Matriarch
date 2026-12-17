package me.zhanghai.android.files.navigation

import android.os.Build
import android.os.Environment
import java8.nio.file.Path
import java8.nio.file.Paths
import me.zhanghai.android.files.compat.EnvironmentCompat2
import me.zhanghai.android.files.provider.linux.isLinuxPath
import java.io.File

/**
 * Where screenshots are saved differs between devices: Samsung uses DCIM/Screenshots, AOSP uses
 * Pictures/Screenshots.
 */
object ScreenshotDirectory {
    private val dcimDirectory: File
        get() = getDirectory(Environment.DIRECTORY_DCIM)

    private val picturesDirectory: File
        get() = getDirectory(Environment.DIRECTORY_PICTURES)

    private val candidates: List<File>
        get() {
            val isSamsung = Build.MANUFACTURER.equals("samsung", true)
            // In order of preference when the file system can't tell.
            return if (isSamsung) {
                listOf(dcimDirectory, picturesDirectory)
            } else {
                listOf(picturesDirectory, dcimDirectory)
            }
        }

    /** The existing screenshot directory that changed last, or else the usual one for the device. */
    val defaultPath: Path
        get() {
            val candidates = candidates
            val directory = candidates.filter { it.isDirectory }.maxByOrNull { it.lastModified() }
                ?: candidates.first()
            return Paths.get(directory.path)
        }

    fun isScreenshotDirectory(path: Path): Boolean =
        path.isLinuxPath && candidates.any { it.path == path.toString() }

    /**
     * Replaces a screenshot directory that doesn't exist with one that does. Other paths are returned
     * as is.
     */
    fun resolve(path: Path): Path =
        if (isScreenshotDirectory(path) && !File(path.toString()).isDirectory) defaultPath else path

    private fun getDirectory(type: String): File =
        @Suppress("DEPRECATION")
        File(
            Environment.getExternalStoragePublicDirectory(type),
            EnvironmentCompat2.DIRECTORY_SCREENSHOTS
        )
}
