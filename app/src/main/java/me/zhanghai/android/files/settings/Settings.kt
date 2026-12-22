/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.os.Environment
import android.text.TextUtils
import java8.nio.file.Path
import java8.nio.file.Paths
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.filelist.FileSortOptions
import me.zhanghai.android.files.filelist.FileViewType
import me.zhanghai.android.files.filelist.OpenApkDefaultAction
import me.zhanghai.android.files.navigation.BookmarkDirectory
import me.zhanghai.android.files.navigation.ScreenshotDirectory
import me.zhanghai.android.files.navigation.StandardDirectorySettings
import me.zhanghai.android.files.provider.root.RootStrategy
import me.zhanghai.android.files.storage.FileSystemRoot
import me.zhanghai.android.files.storage.PrimaryStorageVolume
import me.zhanghai.android.files.storage.Storage
import me.zhanghai.android.files.theme.night.NightMode

object Settings {
    /** The settings file that is excluded from backups; its name is also in the backup rules. */
    const val SECURE_FILE_SUFFIX = "secure"

    val STORAGES: SettingLiveData<List<Storage>> =
        // Holds passwords, private keys and tokens: encrypted, and in a file of its own that is
        // left out of backups (see res/xml/backup_rules.xml).
        ParcelValueSettingLiveData(
            SECURE_FILE_SUFFIX, R.string.pref_key_storages, null,
            listOf(FileSystemRoot(null, true), PrimaryStorageVolume(null, true)), true
        )

    val FILE_LIST_DEFAULT_DIRECTORY: SettingLiveData<Path> =
        ParcelValueSettingLiveData(
            R.string.pref_key_file_list_default_directory,
            @Suppress("DEPRECATION")
            Paths.get(Environment.getExternalStorageDirectory().absolutePath)
        )

    /** A ring after each storage in the drawer shows the space used. */
    val DRAWER_USAGE_RING: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_drawer_usage_ring, R.bool.pref_default_value_drawer_usage_ring
        )

    val DRAWER_USAGE_WARNING_PERCENT: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_drawer_usage_warning_percent,
            R.string.pref_default_value_drawer_usage_warning_percent
        )

    val DRAWER_USAGE_CRITICAL_PERCENT: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_drawer_usage_critical_percent,
            R.string.pref_default_value_drawer_usage_critical_percent
        )

    val DRAWER_USAGE_WARNING_COLOR: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_drawer_usage_warning_color,
            R.string.pref_default_value_drawer_usage_warning_color
        )

    val DRAWER_USAGE_CRITICAL_COLOR: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_drawer_usage_critical_color,
            R.string.pref_default_value_drawer_usage_critical_color
        )

    /** The latest include and exclude lists of the search dialog, newest first, one per line. */
    val SEARCH_INCLUDE_HISTORY: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_search_include_history, R.string.pref_default_value_search_history
        )

    val SEARCH_EXCLUDE_HISTORY: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_search_exclude_history, R.string.pref_default_value_search_history
        )

    val SEARCH_RECURSIVE: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_search_recursive, R.bool.pref_default_value_search_recursive
        )

    /** `any`, `files` or `folders`. */
    val SEARCH_OBJECTS: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_search_objects, R.string.pref_default_value_search_objects
        )

    val FILE_LIST_PERSISTENT_DRAWER_OPEN: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_file_list_persistent_drawer_open,
            R.bool.pref_default_value_file_list_persistent_drawer_open
        )

    val FILE_LIST_SHOW_HIDDEN_FILES: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_file_list_show_hidden_files,
            R.bool.pref_default_value_file_list_show_hidden_files
        )

    val FILE_LIST_VIEW_TYPE: SettingLiveData<FileViewType> =
        EnumSettingLiveData(
            R.string.pref_key_file_list_view_type, R.string.pref_default_value_file_list_view_type,
            FileViewType::class.java
        )

    val FILE_LIST_SORT_OPTIONS: SettingLiveData<FileSortOptions> =
        ParcelValueSettingLiveData(
            R.string.pref_key_file_list_sort_options,
            FileSortOptions(FileSortOptions.By.NAME, FileSortOptions.Order.ASCENDING, true)
        )

    // Matriarch: the choices of the Create archive dialog, see ArchiveCreateOptions.serialize().
    val CREATE_ARCHIVE_OPTIONS: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_create_archive_options, R.string.pref_default_value_create_archive_options
        )

    val FTP_SERVER_ANONYMOUS_LOGIN: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_ftp_server_anonymous_login,
            R.bool.pref_default_value_ftp_server_anonymous_login
        )

    val FTP_SERVER_USERNAME: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_ftp_server_username, R.string.pref_default_value_ftp_server_username
        )

    val FTP_SERVER_PASSWORD: SettingLiveData<String> =
        EncryptedStringSettingLiveData(
            R.string.pref_key_ftp_server_password, R.string.pref_default_value_empty
        )

    val FTP_SERVER_PORT: SettingLiveData<Int> =
        IntegerSettingLiveData(
            R.string.pref_key_ftp_server_port, R.integer.pref_default_value_ftp_server_port
        )

    val FTP_SERVER_HOME_DIRECTORY: SettingLiveData<Path> =
        ParcelValueSettingLiveData(
            R.string.pref_key_ftp_server_home_directory,
            @Suppress("DEPRECATION")
            Paths.get(Environment.getExternalStorageDirectory().absolutePath)
        )

    val FTP_SERVER_WRITABLE: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_ftp_server_writable, R.bool.pref_default_value_ftp_server_writable
        )

    val SFTP_SERVER_USERNAME: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_sftp_server_username, R.string.pref_default_value_sftp_server_username
        )

    val SFTP_SERVER_PASSWORD: SettingLiveData<String> =
        EncryptedStringSettingLiveData(
            R.string.pref_key_sftp_server_password, R.string.pref_default_value_empty
        )

    /** One OpenSSH public key per line, as in `authorized_keys`. */
    val SFTP_SERVER_AUTHORIZED_KEYS: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_sftp_server_authorized_keys, R.string.pref_default_value_empty
        )

    val SFTP_SERVER_PORT: SettingLiveData<Int> =
        IntegerSettingLiveData(
            R.string.pref_key_sftp_server_port, R.integer.pref_default_value_sftp_server_port
        )

    val SFTP_SERVER_HOME_DIRECTORY: SettingLiveData<Path> =
        ParcelValueSettingLiveData(
            R.string.pref_key_sftp_server_home_directory,
            @Suppress("DEPRECATION")
            Paths.get(Environment.getExternalStorageDirectory().absolutePath)
        )

    val SFTP_SERVER_WRITABLE: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_sftp_server_writable, R.bool.pref_default_value_sftp_server_writable
        )

    val ACCENT_COLOR: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_accent_color, R.string.pref_default_value_accent_color
        )

    /** A system font family name such as "serif", or "default". */
    val FONT: SettingLiveData<String> =
        StringSettingLiveData(R.string.pref_key_font, R.string.pref_default_value_font)

    /** The text size of the app in percent of the system's. */
    val TEXT_SIZE: SettingLiveData<String> =
        StringSettingLiveData(R.string.pref_key_text_size, R.string.pref_default_value_text_size)

    /** The size of file names in the file list, in percent. */
    val FILE_NAME_TEXT_SIZE: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_file_name_text_size, R.string.pref_default_value_element_text_size
        )

    /** The size of the date and size line in the file list, in percent. */
    val FILE_DETAILS_TEXT_SIZE: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_file_details_text_size, R.string.pref_default_value_element_text_size
        )

    /** The size of the captions in the navigation drawer, in percent of the 14sp body text. */
    val DRAWER_CAPTION_TEXT_SIZE: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_drawer_caption_text_size,
            R.string.pref_default_value_drawer_caption_text_size
        )

    /** The shape of the [+] button: circle, rounded, soft or cut. */
    val ADD_BUTTON_SHAPE: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_add_button_shape, R.string.pref_default_value_add_button_shape
        )

    /** The size of the [+] button in dp (56 is the standard one). */
    val ADD_BUTTON_SIZE: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_add_button_size, R.string.pref_default_value_add_button_size
        )

    /**
     * Where the [+] button sits: "default" (the bottom end corner) or "x,y", each from 0 to 1 of the
     * room the button has inside the file list (0,0 top start, 1,1 bottom end).
     */
    val ADD_BUTTON_POSITION: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_add_button_position, R.string.pref_default_value_add_button_position
        )

    val NIGHT_MODE: SettingLiveData<NightMode> =
        EnumSettingLiveData(
            R.string.pref_key_night_mode, R.string.pref_default_value_night_mode,
            NightMode::class.java
        )

    val FILE_NAME_ELLIPSIZE: SettingLiveData<TextUtils.TruncateAt> =
        EnumSettingLiveData(
            R.string.pref_key_file_name_ellipsize, R.string.pref_default_value_file_name_ellipsize,
            TextUtils.TruncateAt::class.java
        )

    val STANDARD_DIRECTORY_SETTINGS: SettingLiveData<List<StandardDirectorySettings>> =
        ParcelValueSettingLiveData(R.string.pref_key_standard_directory_settings, emptyList())

    val BOOKMARK_DIRECTORIES: SettingLiveData<List<BookmarkDirectory>> =
        ParcelValueSettingLiveData(
            R.string.pref_key_bookmark_directories, listOf(
                BookmarkDirectory(
                    application.getString(R.string.settings_bookmark_directory_screenshots),
                    ScreenshotDirectory.defaultPath
                )
            )
        )

    // Bookmark ID to icon spec, see BookmarkIcons. Kept apart so that the stored bookmark list keeps
    // its format.
    val BOOKMARK_ICONS: SettingLiveData<Map<Long, String>> =
        ParcelValueSettingLiveData(R.string.pref_key_bookmark_icons, emptyMap())

    // Removable storage (SD card) key to the name chosen in the drawer; storages keep their own.
    val STORAGE_NAMES: SettingLiveData<Map<Long, String>> =
        ParcelValueSettingLiveData(R.string.pref_key_storage_names, emptyMap())

    // Removable storage key to its place among the drawer's storages (0 = first).
    val VOLUME_POSITIONS: SettingLiveData<Map<Long, Int>> =
        ParcelValueSettingLiveData(R.string.pref_key_volume_positions, emptyMap())

    /** Days after which what is in the trash is deleted for good; 0 for never. */
    val TRASH_RETENTION_DAYS: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_trash_retention_days, R.string.pref_default_value_trash_retention_days
        )

    // The file association rules as JSON, see FileAssociations.
    val FILE_ASSOCIATIONS: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_file_associations, R.string.pref_default_value_file_associations
        )

    /** Lines between the rows of the file list, see GridLines. */
    val GRID_ENABLED: SettingLiveData<Boolean> =
        BooleanSettingLiveData(R.string.pref_key_grid_enabled, R.bool.pref_default_value_grid_enabled)

    /** Their thickness in pixels, 1 to 5. */
    val GRID_WIDTH: SettingLiveData<String> =
        StringSettingLiveData(R.string.pref_key_grid_width, R.string.pref_default_value_grid_width)

    /** `dashed` or `solid`. */
    val GRID_STYLE: SettingLiveData<String> =
        StringSettingLiveData(R.string.pref_key_grid_style, R.string.pref_default_value_grid_style)

    /** `auto` (the text colour, faint) or `custom` (see [GRID_COLOR]). */
    val GRID_COLOR_MODE: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_grid_color_mode, R.string.pref_default_value_grid_color_mode
        )

    /** The colour of the lines in custom mode, `#RRGGBB`. */
    val GRID_COLOR: SettingLiveData<String> =
        StringSettingLiveData(R.string.pref_key_grid_color, R.string.pref_default_value_grid_color)

    /** Keyboard shortcuts that differ from the defaults, as JSON, see Hotkeys. */
    val HOTKEYS: SettingLiveData<String> =
        StringSettingLiveData(R.string.pref_key_hotkeys, R.string.pref_default_value_hotkeys)

    /** Whether keyboard shortcuts work at all. */
    val HOTKEYS_ENABLED: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_hotkeys_enabled, R.bool.pref_default_value_hotkeys_enabled
        )

    /** The package of the text editor, or empty for automatic, see TextEditor. */
    val TEXT_EDITOR: SettingLiveData<String> =
        StringSettingLiveData(R.string.pref_key_text_editor, R.string.pref_default_value_text_editor)

    val ROOT_STRATEGY: SettingLiveData<RootStrategy> =
        EnumSettingLiveData(
            R.string.pref_key_root_strategy, R.string.pref_default_value_root_strategy,
            RootStrategy::class.java
        )

    val ARCHIVE_FILE_NAME_ENCODING: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_archive_file_name_encoding,
            R.string.pref_default_value_archive_file_name_encoding
        )

    val OPEN_APK_DEFAULT_ACTION: SettingLiveData<OpenApkDefaultAction> =
        EnumSettingLiveData(
            R.string.pref_key_open_apk_default_action,
            R.string.pref_default_value_open_apk_default_action,
            OpenApkDefaultAction::class.java
        )

    /** A `DateTimeFormatter` pattern for dates in the file list; empty for the system's format. */
    val DATE_FORMAT: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_date_format, R.string.pref_default_value_date_format
        )

    val DATE_UPPERCASE: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_date_uppercase, R.bool.pref_default_value_date_uppercase
        )

    /** The largest file size in MiB whose checksums are calculated automatically; -1 for no limit. */
    val CHECKSUM_AUTO_CALCULATE_MAX_SIZE: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_checksum_auto_calculate_max_size,
            R.string.pref_default_value_checksum_auto_calculate_max_size
        )

    /** The name of the algorithm last used to generate a checksum file. */
    val CHECKSUM_ALGORITHM: SettingLiveData<String> =
        StringSettingLiveData(
            R.string.pref_key_checksum_algorithm, R.string.pref_default_value_checksum_algorithm
        )

    /** Whether saved credentials need the fingerprint (or screen lock) to be used or edited. */
    val SECURITY_REQUIRE_UNLOCK: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_security_require_unlock, R.bool.pref_default_value_security_require_unlock
        )

    /** Ids of the SFTP servers that ask for the private key's passphrase instead of storing it. */
    val SFTP_ASK_PASSPHRASE: SettingLiveData<Set<String>> =
        StringSetSettingLiveData(
            R.string.pref_key_sftp_ask_passphrase, R.array.pref_default_value_sftp_ask_passphrase
        )

    /** Whether the libraries are looked up online in the background, at most once a day. */
    val DEPENDENCY_CHECK: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_dependency_check, R.bool.pref_default_value_dependency_check
        )

    /** Names of the algorithms shown in file properties and offered for generating. */
    val CHECKSUM_ALGORITHMS: SettingLiveData<Set<String>> =
        StringSetSettingLiveData(
            R.string.pref_key_checksum_algorithms, R.array.pref_default_value_checksum_algorithms
        )

    val SHOW_PDF_THUMBNAIL_PRE_28: SettingLiveData<Boolean> = BooleanSettingLiveData(
        R.string.pref_key_show_pdf_thumbnail_pre_28,
        R.bool.pref_default_value_show_pdf_thumbnail_pre_28
    )

    val READ_REMOTE_FILES_FOR_THUMBNAIL: SettingLiveData<Boolean> =
        BooleanSettingLiveData(
            R.string.pref_key_read_remote_files_for_thumbnail,
            R.bool.pref_default_value_read_remote_files_for_thumbnail
        )
}
