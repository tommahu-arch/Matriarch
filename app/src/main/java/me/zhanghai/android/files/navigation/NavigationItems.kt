/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Environment
import android.os.storage.StorageVolume
import androidx.annotation.DrawableRes
import androidx.annotation.Size
import androidx.annotation.StringRes
import java8.nio.file.Path
import java8.nio.file.Paths
import me.zhanghai.android.files.R
import me.zhanghai.android.files.about.AboutActivity
import me.zhanghai.android.files.compat.getDrawableCompat
import me.zhanghai.android.files.dependencies.DependenciesActivity
import me.zhanghai.android.files.dependencies.DependencyCheck
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.compat.getDescriptionCompat
import me.zhanghai.android.files.compat.isPrimaryCompat
import me.zhanghai.android.files.compat.pathCompat
import me.zhanghai.android.files.file.JavaFile
import me.zhanghai.android.files.file.asFileSize
import me.zhanghai.android.files.sftpserver.FileServersActivity
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.settings.SettingsActivity
import me.zhanghai.android.files.storage.AddStorageDialogActivity
import me.zhanghai.android.files.storage.FileSystemRoot
import me.zhanghai.android.files.storage.Storage
import me.zhanghai.android.files.storage.StorageSpace
import me.zhanghai.android.files.storage.StorageVolumeListLiveData
import me.zhanghai.android.files.trash.TrashActivity
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.isMounted
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.supportsExternalStorageManager
import me.zhanghai.android.files.util.valueCompat

val navigationItems: List<NavigationItem?>
    get() =
        mutableListOf<NavigationItem?>().apply {
            // Split view first, with a separator below it (owner request 2026-12-20).
            add(SplitViewMenuItem())
            add(null)
            addAll(storageEntries.map { it.item })
            add(AddStorageItem())
            val bookmarkDirectoryItems = bookmarkDirectoryItems
            if (bookmarkDirectoryItems.isNotEmpty()) {
                add(null)
                // A separator is a null item, a divider; never two in a row.
                for (item in bookmarkDirectoryItems) {
                    if (item != null || lastOrNull() != null) {
                        add(item)
                    }
                }
            }
            if (lastOrNull() != null) {
                add(null)
            }
            add(trashItem)
            add(null)
            addAll(menuItems)
        }

private class StorageEntry(val isVolume: Boolean, val key: Long, val item: NavigationItem)

/**
 * Storages and removable volumes in the order of the drawer. A volume's place is its absolute
 * index in this list ([Settings.VOLUME_POSITIONS]); without one it comes last.
 */
private val storageEntries: List<StorageEntry>
    get() {
        val entries = storageItems.map { StorageEntry(false, it.id, it) }.toMutableList()
        if (Environment::class.supportsExternalStorageManager()) {
            // Starting with R, we can get read/write access to non-primary storage volumes with
            // MANAGE_EXTERNAL_STORAGE. However before R, we only have read-only access to them
            // and need to use the Storage Access Framework instead, so hide them in this case
            // to avoid confusion.
            val positions = Settings.VOLUME_POSITIONS.valueCompat
            for (volume in storageVolumeItems.sortedBy { positions[it.key] ?: Int.MAX_VALUE }) {
                val index = minOf(positions[volume.key] ?: entries.size, entries.size)
                entries.add(index, StorageEntry(true, volume.key, volume))
            }
        }
        return entries
    }

/** Moves a storage or removable volume up (-1) or down (1) in the drawer. */
fun moveStorageEntry(key: Long, delta: Int) {
    val entries = storageEntries
    val from = entries.indexOfFirst { it.key == key }
    val to = from + delta
    if (from < 0 || to !in entries.indices) {
        return
    }
    val a = entries[from]
    val b = entries[to]
    val positions = mutableMapOf<Long, Int>()
    entries.forEachIndexed { index, entry -> if (entry.isVolume) positions[entry.key] = index }
    if (!a.isVolume && !b.isVolume) {
        val storages = Settings.STORAGES.valueCompat.toMutableList()
        val x = storages.indexOfFirst { it.id == a.key }
        val y = storages.indexOfFirst { it.id == b.key }
        if (x >= 0 && y >= 0) {
            storages[x] = storages[y].also { storages[y] = storages[x] }
            Settings.STORAGES.putValue(storages)
        }
    } else {
        // A volume swaps places with its neighbour; the storages keep their order.
        if (a.isVolume) positions[a.key] = to
        if (b.isVolume) positions[b.key] = from
    }
    if (positions != Settings.VOLUME_POSITIONS.valueCompat) {
        Settings.VOLUME_POSITIONS.putValue(positions)
    }
}

private fun storageAppearanceIntent(
    key: Long, isVolume: Boolean, title: String, defaultName: String, @DrawableRes defaultIconRes: Int,
    editIntent: Intent?
): Intent =
    StorageAppearanceDialogActivity::class.createIntent().putArgs(
        StorageAppearanceDialogFragment.Args(
            key, isVolume, title, defaultName, defaultIconRes, editIntent
        )
    )

private val storageItems: List<NavigationItem>
    @Size(min = 0)
    get() =
        Settings.STORAGES.valueCompat.filter {
            // Without root or Shizuku there is little to see in the root directory.
            it.isVisible && (it !is FileSystemRoot || RootAvailableLiveData.valueCompat)
        }.map {
            if (it.path != null) PathStorageItem(it) else IntentStorageItem(it)
        }

private abstract class PathItem(val path: Path) : NavigationItem() {
    override fun isChecked(listener: Listener): Boolean = listener.currentPath == path

    override fun onClick(listener: Listener) {
        if (this is NavigationRoot) {
            listener.navigateToRoot(path)
        } else {
            listener.navigateTo(path)
        }
        listener.closeNavigationDrawer()
    }
}

private class PathStorageItem(
    private val storage: Storage
) : PathItem(storage.path!!), NavigationRoot {
    init {
        require(storage.isVisible)
    }

    override val id: Long
        get() = storage.id

    override val iconRes: Int
        @DrawableRes
        get() = storage.iconRes

    override fun getTitle(context: Context): String = storage.getName(context)

    override fun getSubtitle(context: Context): String? =
        storage.linuxPath?.let { getStorageSubtitle(it, context) }
            ?: StorageSpace.peek(storage)?.let { formatStorageSpace(it.free, it.total, context) }

    override fun getIcon(context: Context): Drawable =
        BookmarkIcons.load(context, Settings.BOOKMARK_ICONS.valueCompat[storage.id])
            ?: super.getIcon(context)

    override val isIconTinted: Boolean
        get() = BookmarkIcons.load(application, Settings.BOOKMARK_ICONS.valueCompat[storage.id]) == null ||
            BookmarkIcons.isTinted(Settings.BOOKMARK_ICONS.valueCompat[storage.id])

    override fun onLongClick(listener: Listener): Boolean {
        val context = application
        listener.launchIntent(
            storageAppearanceIntent(
                storage.id, false, getTitle(context), storage.getDefaultName(context), iconRes,
                storage.createEditIntent()
            )
        )
        return true
    }

    override fun getName(context: Context): String = getTitle(context)
}

private class IntentStorageItem(
    private val storage: Storage
) : NavigationItem() {
    init {
        require(storage.isVisible)
    }

    override val id: Long
        get() = storage.id

    override val iconRes: Int
        @DrawableRes
        get() = storage.iconRes

    override fun getTitle(context: Context): String = storage.getName(context)

    override fun onClick(listener: Listener) {
        listener.launchIntent(storage.createIntent()!!)
        listener.closeNavigationDrawer()
    }

    override fun getIcon(context: Context): Drawable =
        BookmarkIcons.load(context, Settings.BOOKMARK_ICONS.valueCompat[storage.id])
            ?: super.getIcon(context)

    override val isIconTinted: Boolean
        get() = BookmarkIcons.load(application, Settings.BOOKMARK_ICONS.valueCompat[storage.id]) == null ||
            BookmarkIcons.isTinted(Settings.BOOKMARK_ICONS.valueCompat[storage.id])

    override fun onLongClick(listener: Listener): Boolean {
        val context = application
        listener.launchIntent(
            storageAppearanceIntent(
                storage.id, false, getTitle(context), storage.getDefaultName(context), iconRes,
                storage.createEditIntent()
            )
        )
        return true
    }
}

private val storageVolumeItems: List<StorageVolumeItem>
    @Size(min = 0)
    get() =
        StorageVolumeListLiveData.valueCompat.filter { !it.isPrimaryCompat && it.isMounted }
            .map { StorageVolumeItem(it) }

private class StorageVolumeItem(
    private val storageVolume: StorageVolume
) : PathItem(Paths.get(storageVolume.pathCompat)), NavigationRoot {
    override val id: Long
        get() = storageVolume.hashCode().toLong()

    /** Stable across mounts (the UUID, else the path), for the icon, name and position. */
    val key: Long = "volume:${storageVolume.uuid ?: storageVolume.pathCompat}".hashCode().toLong()

    override val iconRes: Int
        @DrawableRes
        get() = R.drawable.sd_card_icon_white_24dp

    override fun getIcon(context: Context): Drawable =
        BookmarkIcons.load(context, Settings.BOOKMARK_ICONS.valueCompat[key]) ?: super.getIcon(context)

    override val isIconTinted: Boolean
        get() = BookmarkIcons.load(application, Settings.BOOKMARK_ICONS.valueCompat[key]) == null ||
            BookmarkIcons.isTinted(Settings.BOOKMARK_ICONS.valueCompat[key])

    override fun getTitle(context: Context): String =
        Settings.STORAGE_NAMES.valueCompat[key] ?: storageVolume.getDescriptionCompat(context)

    override fun onLongClick(listener: Listener): Boolean {
        val context = application
        listener.launchIntent(
            storageAppearanceIntent(
                key, true, getTitle(context), storageVolume.getDescriptionCompat(context), iconRes, null
            )
        )
        return true
    }

    override fun getSubtitle(context: Context): String? =
        getStorageSubtitle(storageVolume.pathCompat, context)

    override fun getName(context: Context): String = getTitle(context)
}

private fun getStorageSubtitle(linuxPath: String, context: Context): String? {
    var totalSpace = JavaFile.getTotalSpace(linuxPath)
    val freeSpace: Long
    when {
        totalSpace != 0L -> freeSpace = JavaFile.getFreeSpace(linuxPath)
        linuxPath == FileSystemRoot.LINUX_PATH -> {
            // Root directory may not be an actual partition on legacy Android versions (can be
            // a ramdisk instead). On modern Android the system partition will be mounted as
            // root instead so let's try with the system partition again.
            // @see https://source.android.com/devices/bootloader/system-as-root
            val systemPath = Environment.getRootDirectory().path
            totalSpace = JavaFile.getTotalSpace(systemPath)
            freeSpace = JavaFile.getFreeSpace(systemPath)
        }
        else -> freeSpace = 0
    }
    if (totalSpace == 0L) {
        return null
    }
    return formatStorageSpace(freeSpace, totalSpace, context)
}

private fun formatStorageSpace(freeSpace: Long, totalSpace: Long, context: Context): String {
    val freeSpaceString = freeSpace.asFileSize().formatHumanReadable(context)
    if (totalSpace <= 0) {
        // Some servers only say how much is left.
        return context.getString(R.string.navigation_storage_subtitle_free_format, freeSpaceString)
    }
    val totalSpaceString = totalSpace.asFileSize().formatHumanReadable(context)
    return context.getString(
        R.string.navigation_storage_subtitle_format, freeSpaceString, totalSpaceString
    )
}

private class AddStorageItem : NavigationItem() {
    override val id: Long = R.string.navigation_add_storage.toLong()

    @DrawableRes
    override val iconRes: Int = R.drawable.add_icon_white_24dp

    override fun getTitle(context: Context): String =
        context.getString(R.string.navigation_add_storage)

    override fun onClick(listener: Listener) {
        listener.launchIntent(AddStorageDialogActivity::class.createIntent())
    }
}

val standardDirectories: List<StandardDirectory>
    get() {
        val settingsMap = Settings.STANDARD_DIRECTORY_SETTINGS.valueCompat.associateBy { it.id }
        return defaultStandardDirectories.map {
            val settings = settingsMap[it.key]
            if (settings != null) it.withSettings(settings) else it
        }
    }

private const val relativePathSeparator = ":"

private val defaultStandardDirectories: List<StandardDirectory>
    // HACK: Show QQ, TIM and WeChat standard directories based on whether the directory exists.
    get() =
        DEFAULT_STANDARD_DIRECTORIES.mapNotNull {
            when (it.iconRes) {
                R.drawable.qq_icon_white_24dp, R.drawable.tim_icon_white_24dp,
                R.drawable.wechat_icon_white_24dp -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        // Direct access to Android/data is blocked since Android 11.
                        null
                    } else {
                        for (relativePath in it.relativePath.split(relativePathSeparator)) {
                            val path = getExternalStorageDirectory(relativePath)
                            if (JavaFile.isDirectory(path)) {
                                return@mapNotNull it.copy(relativePath = relativePath)
                            }
                        }
                        null
                    }
                }
                else -> it
            }
        }

// @see android.os.Environment#STANDARD_DIRECTORIES
private val DEFAULT_STANDARD_DIRECTORIES = listOf(
    StandardDirectory(
        R.drawable.alarm_icon_white_24dp, R.string.navigation_standard_directory_alarms,
        Environment.DIRECTORY_ALARMS, false
    ),
    StandardDirectory(
        R.drawable.camera_icon_white_24dp, R.string.navigation_standard_directory_dcim,
        Environment.DIRECTORY_DCIM, true
    ),
    StandardDirectory(
        R.drawable.document_icon_white_24dp, R.string.navigation_standard_directory_documents,
        Environment.DIRECTORY_DOCUMENTS, false),
    StandardDirectory(
        R.drawable.download_icon_white_24dp, R.string.navigation_standard_directory_downloads,
        Environment.DIRECTORY_DOWNLOADS, true
    ),
    StandardDirectory(
        R.drawable.video_icon_white_24dp, R.string.navigation_standard_directory_movies,
        Environment.DIRECTORY_MOVIES, true
    ),
    StandardDirectory(
        R.drawable.audio_icon_white_24dp, R.string.navigation_standard_directory_music,
        Environment.DIRECTORY_MUSIC, true
    ),
    StandardDirectory(
        R.drawable.notification_icon_white_24dp,
        R.string.navigation_standard_directory_notifications, Environment.DIRECTORY_NOTIFICATIONS,
        false
    ),
    StandardDirectory(
        R.drawable.image_icon_white_24dp, R.string.navigation_standard_directory_pictures,
        Environment.DIRECTORY_PICTURES, true
    ),
    StandardDirectory(
        R.drawable.podcast_icon_white_24dp, R.string.navigation_standard_directory_podcasts,
        Environment.DIRECTORY_PODCASTS, false
    ),
    StandardDirectory(
        R.drawable.ringtone_icon_white_24dp, R.string.navigation_standard_directory_ringtones,
        Environment.DIRECTORY_RINGTONES, false
    ),
    StandardDirectory(
        R.drawable.qq_icon_white_24dp, R.string.navigation_standard_directory_qq,
        listOf("Android/data/com.tencent.mobileqq/Tencent/QQfile_recv", "Tencent/QQfile_recv")
            .joinToString(relativePathSeparator), true
    ),
    StandardDirectory(
        R.drawable.tim_icon_white_24dp, R.string.navigation_standard_directory_tim,
        listOf("Android/data/com.tencent.tim/Tencent/TIMfile_recv", "Tencent/TIMfile_recv")
            .joinToString(relativePathSeparator), true
    ),
    StandardDirectory(
        R.drawable.wechat_icon_white_24dp, R.string.navigation_standard_directory_wechat,
        listOf("Android/data/com.tencent.mm/MicroMsg/Download", "Tencent/MicroMsg/Download")
            .joinToString(relativePathSeparator), true
    )
)

internal fun getExternalStorageDirectory(relativePath: String): String =
    @Suppress("DEPRECATION")
    Environment.getExternalStoragePublicDirectory(relativePath).path

private val bookmarkDirectoryItems: List<NavigationItem?>
    @Size(min = 0)
    get() = Settings.BOOKMARK_DIRECTORIES.valueCompat.map {
        if (it.isSeparator) null
        else BookmarkDirectoryItem(it.copy(path = ScreenshotDirectory.resolve(it.path)))
    }

private class BookmarkDirectoryItem(
    private val bookmarkDirectory: BookmarkDirectory
) : PathItem(bookmarkDirectory.path) {
    // We cannot simply use super.getId() because different bookmark directories may have
    // the same path.
    override val id: Long
        get() = bookmarkDirectory.id

    @DrawableRes
    override val iconRes: Int =
        if (ScreenshotDirectory.isScreenshotDirectory(bookmarkDirectory.path)) {
            R.drawable.screenshot_icon_white_24dp
        } else {
            R.drawable.directory_icon_white_24dp
        }

    override fun getIcon(context: Context): Drawable =
        BookmarkIcons.load(context, bookmarkDirectory.icon) ?: super.getIcon(context)

    override val isIconTinted: Boolean
        get() = BookmarkIcons.load(application, bookmarkDirectory.icon) == null ||
            BookmarkIcons.isTinted(bookmarkDirectory.icon)

    override fun getTitle(context: Context): String = bookmarkDirectory.name

    override fun onLongClick(listener: Listener): Boolean {
        listener.launchIntent(
            EditBookmarkDirectoryDialogActivity::class.createIntent()
                .putArgs(EditBookmarkDirectoryDialogFragment.Args(bookmarkDirectory))
        )
        return true
    }
}

private val trashItem: NavigationItem
    get() = IntentMenuItem(
        R.drawable.trash_icon_white_24dp, R.string.navigation_trash,
        TrashActivity::class.createIntent()
    )

private val menuItems: List<NavigationItem>
    @Size(5)
    get() = listOf(
        IntentMenuItem(
            R.drawable.shared_directory_icon_white_24dp, R.string.navigation_file_servers,
            FileServersActivity::class.createIntent()
        ),
        IntentMenuItem(
            R.drawable.settings_icon_white_24dp, R.string.navigation_settings,
            SettingsActivity::class.createIntent()
        ),
        DependenciesMenuItem(),
        IntentMenuItem(
            R.drawable.about_icon_white_24dp, R.string.navigation_about,
            AboutActivity::class.createIntent()
        ),
        ExitMenuItem()
    )

private class ExitMenuItem : MenuItem(R.drawable.exit_icon_white_24dp, R.string.navigation_exit) {
    override val id: Long
        get() = R.string.navigation_exit.toLong()

    override fun onClick(listener: Listener) {
        listener.closeNavigationDrawer()
        listener.requestExit()
    }
}

/** Becomes a (white, like the others) warning triangle when the last check found an update or a vulnerability. */
private class DependenciesMenuItem : MenuItem(
    R.drawable.dependencies_icon_white_24dp, R.string.navigation_dependencies
) {
    private val hasWarning: Boolean
        get() = DependencyCheck.hasWarningLiveData.value == true

    override val id: Long
        get() = R.string.navigation_dependencies.toLong()

    override fun getIcon(context: Context): Drawable =
        context.getDrawableCompat(
            if (hasWarning) R.drawable.warning_icon_white_24dp else R.drawable.dependencies_icon_white_24dp
        )

    override fun onClick(listener: Listener) {
        listener.launchIntent(DependenciesActivity::class.createIntent())
        listener.closeNavigationDrawer()
    }
}

private class SplitViewMenuItem : MenuItem(
    R.drawable.split_view_icon_white_24dp, R.string.navigation_split_view
) {
    override val id: Long
        get() = R.string.navigation_split_view.toLong()

    override fun isChecked(listener: Listener): Boolean = listener.isSplitView

    override fun onClick(listener: Listener) {
        listener.toggleSplitView()
        listener.closeNavigationDrawer()
    }
}

private abstract class MenuItem(
    @DrawableRes override val iconRes: Int,
    @StringRes val titleRes: Int
) : NavigationItem() {
    override fun getTitle(context: Context): String = context.getString(titleRes)
}

private class IntentMenuItem(
    @DrawableRes iconRes: Int,
    @StringRes titleRes: Int,
    private val intent: Intent
) : MenuItem(iconRes, titleRes) {
    override val id: Long
        get() = intent.component.hashCode().toLong()

    override fun onClick(listener: Listener) {
        listener.launchIntent(intent)
        listener.closeNavigationDrawer()
    }
}
