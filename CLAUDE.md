# Matriarch

Personal fork of the Android file manager Material Files (https://github.com/zhanghai/MaterialFiles,
GPL-3.0).
Fork: https://github.com/tommahu-arch/Matriarch (`origin`, branch `main`); upstream is `zhanghai/MaterialFiles`
(`upstream`, branch `master`). Push only when the owner asks. Merge upstream with
`git fetch upstream && git merge upstream/master`.

## Licence rules
- Authorship of Matriarch's own code and files: "tommahu and Claude" (file headers `Copyright (c) 2026 tommahu and
  Claude`, README licence section). Upstream headers stay as they are.
- Stays GPL-3.0. Keep upstream copyright headers and LICENSE; keep the "Changes from Material Files" list in
  README.md up to date.
- `applicationId` is `io.matriarch.files`. The namespace and packages stay `me.zhanghai.android.files`, and class,
  style and theme names are unchanged, to keep upstream merges clean. Do not mass-rename.

## Decisions
- No Firebase, analytics or crash reporting (removed 2026-12-17). After an upstream merge, check that
  `//#ifdef NONFREE` blocks, `google-services.json` and `nonfree/FirebaseInitializer.kt` have not come back.
- Material 3 only (owner, 2026-12-17). The old style's themes are deleted; `values/themes.xml` only aliases the manifest
  names to the `.Material3` themes. Upstream changes to the old style's themes can be dropped on merge. Some
  `isMaterial3Theme` else branches remain unused, left to keep merges easy.
- Accent colour (`theme/custom/AccentColor*`): a hex seed for Material's content-based dynamic colours (Android 12+),
  default `#6BA57E`, or "system". The "Black night mode" switch was removed 2026-12-22 (a custom dark Background of `#000000` does the same).
- Screenshots bookmark (`navigation/ScreenshotDirectory.kt`): DCIM/Screenshots or Pictures/Screenshots, whichever
  exists (latest changed wins), Samsung falling back to DCIM. A saved bookmark is redirected only if it points at
  one of the two and that one is missing.
- Drawer icons: `root_directory_`, `phone_` (internal storage) and `screenshot_icon_white_24dp` (own drawings, the last
  inspired by Arcticons' Screenshot Tile).
- The drawer hides the root directory unless su or Shizuku is available and root access isn't "Never"
  (`navigation/RootAvailableLiveData.kt`). Its icon is a phone with a `/`.
- Safe local copy and move (`provider/linux/LinuxCopyMove.kt`, roadmap item 1): a regular file is copied to
  `.matriarch-<random>.part` beside the target, fsynced, compared byte for byte with the source (after
  `posix_fadvise(DONTNEED)` on the copy, a hint) and then renamed over the target; the parent directory is fsynced. A
  move renames, or else copies and verifies before deleting the source, and never deletes the target or the copy
  beforehand. Progress counts copy and verify as half each. Not covered yet: copies to or from remote storage and
  archives (`ForeignCopyMove`), resuming, retries, a setting to turn verification off.
- Checksums (`fileproperties/checksum/`): files use the `sha256sum` format (`hash  relative/path`, paths relative to the
  checksum file, `/` separators, GNU backslash escapes); extensions crc32/md5/sha1/sha256/sha512 (+ `sfv`, `*sum`)
  select the algorithm on verify. Properties tab auto-hashes up to `CHECKSUM_AUTO_CALCULATE_MAX_SIZE` MiB (default
  128, -1 = any), otherwise per-algorithm "tap to calculate". Algorithms (`ChecksumInfo.Algorithm`): CRC32, CRC32C, Adler-32, XXH64, MD5, SHA-1/224/256/384/512, SHA3-256/512,
  BLAKE2b (512), BLAKE3 (256); SHA-3, BLAKE2b/3, XXH64 and CRC32C are own `MessageDigest`s (Android guarantees no
  SHA-3, CRC32C needs API 24), tested against reference vectors. `Settings.CHECKSUM_ALGORITHMS` (names, default CRC32,
  MD5, SHA-1, 256, 512) limits what the Properties tab computes and the Generate dialog offers; verify takes any
  algorithm by extension (aliases in the enum). Verify dialog lists every file with a tick and its hash.
  `GenerateChecksumFileJob`/`SaveChecksumFileJob` live at
  the end of `FileJobs.kt` and never overwrite or delete an existing checksum file. Verify is a dialog with its own
  view model, not a file job. Unit tests: `./gradlew :app:testDebugUnitTest`.
- Font and text size (`ui/FontHelper.kt`, `ui/FontViewInflater.kt`, `app/AppActivity.kt`): Material's text styles take
  their font from string resources, so a theme cannot change it. The themes set `viewInflaterClass` to
  `FontViewInflater`, which applies the chosen system font family to inflated text views, keeping weight and
  italics (monospace views keep theirs); `FontToolbar` and the two toolbar subclasses cover titles that toolbars
  create themselves. Text size scales `fontScale` in `AppActivity.attachBaseContext`. Both recreate activities when
  changed. Text set in code with `setTextAppearance` later is not covered. `FontViewInflater` and `FontToolbar` are
  instantiated by name, so `proguard-rules.pro` must keep them or release builds silently ignore the font. Per-element
  sizes (`settings/TextSizes*`, `ui/ScaledTextSize.kt`) are percentages of the size the layout gives.
- Settings > Colors (owner request 2026-12-20; was "Custom colors", summary "Application theme colors"): the Theme color (`AccentColorPreference`) is its first item, no longer in the main settings list; the screen observes `Settings.ACCENT_COLOR` itself. "Highlight" lost its "(+ button)". Role `FOLDER` ("Folder color", dark and light, default `#668BA6` for both, Auto = Material primary): the folder icon's front panel takes the theme attribute `colorFolder` (= `?colorPrimary`; `ThemeOverlay.MaterialFiles.FolderColor` points it at `@color/folder_color_custom` when a colour is set, `CustomThemeHelper` overrides that resource). The icon is only tinted this way where the activity theme is applied.
- Custom colors (`theme/custom/CustomColors.kt`, `CustomColorPreference.kt`, `settings/CustomColors*`): six roles
  (background, panels, highlight, accent, text, secondary text) for light and dark, stored as hex under
  `key_custom_color_<dark|light>_<role>`, empty = generated. `CustomThemeHelper.applyCustomColors` overrides the
  matching `material_personalized_color_*` and `m3_sys_color_dynamic_*` resources through `ColorResourcesOverride`;
  "on" colours of highlight and accent are picked for readability, and secondary text defaults to the text colour
  faded 25% towards the background. The drawer panel is a
  solid colour when "panels" is set (`NavigationFrameLayout`). Needs dynamic colours (Android 12+).
- About screen (owner, 2026-12-18): must not present Hai Zhang as the author of Matriarch. "View Matriarch on GitHub" goes
  to the fork; the author card is "Original author of Material Files" with a not-affiliated notice and a link to upstream.
  After an upstream merge, check `about_fragment.xml`, `AboutFragment.kt` and the `about_*` strings (also in
  `values-*`, where changed strings were deleted so that English shows) have not reverted.
- Bookmarks (owner request 2026-12-18): the standard folders (DCIM, Downloads, ...) no longer have their own drawer group
  or settings screen; `mergeStandardDirectoriesIntoBookmarks` (`app/AppUpgraders.kt`, run once, own flag) put the
  enabled ones in front of the bookmarks. The bookmark list's [+] offers the missing standard folders
  (`standardDirectories` in `NavigationItems.kt`, kept for that). Icons are specs in `Settings.BOOKMARK_ICONS`
  (bookmark id to spec), not a field of `BookmarkDirectory`, because adding a field would break the stored parcels:
  `res:<key>` (explicit map in `navigation/BookmarkIcons.kt`, not `getIdentifier`, which resource shrinking would
  break), `pack:<package>/<drawable>` (icon packs found by their launcher intent actions, hence `<queries>` in the
  manifest; drawables from `drawable.xml`/`appfilter.xml`), `file:<name>` (PNG/SVG copied to `filesDir/bookmark_icons`,
  deleted when unused). Only built-in icons take the drawer's icon colour. Picker: `BookmarkIconPickerActivity`.
  A separator is a bookmark whose icon spec is `separator` (path unused); the drawer draws it as a divider, never two in
  a row. The edit dialog's path field is free text parsed by `toPathOrNull` (shared with `PathDialogFragment`), with a
  browse button as the end icon.
- Tabs and split view (`filelist/FileListFragment.kt`, `FileListViewModel.kt`, `ui/SplitLayout.kt`, owner request
  2026-12-18): a tab is a saved `TrailData` in the view model (kept in memory only, so tabs are lost when the app
  process dies); the `TabLayout` and [+] sit above the breadcrumb. Split view adds a second `FileListFragment`
  (`Args.isSecondary`, layout `file_list_pane_fragment.xml`) as a child of the first, inside `SplitLayout`, which also
  splits the window insets. The second pane has no drawer and no action bar: it uses its own toolbar menu. Only the
  first pane's `PaneRouter` talks to the drawer and sends it to the pane touched last (`secondaryPaneActiveLiveData`).
  Split view is refused in a picker (`pickOptions`). Each pane has its own tabs. The divider (16 dp, handle in its middle) drags; a long press shows close / swap panes
  (`swapTabsWith` trades the panes' tabs) / equal size. Touches on the permanent drawer (wide landscape) do not make the
  first pane active. Tried on the SM-X946B in
  landscape and portrait (2026-12-18).
- File list layout (owner request 2026-12-18, modelled on MiXplorer's use of the screen): the toolbar no longer scrolls
  (`file_list_toolbar_scroll_flags` is `noScroll` everywhere); toolbar 52 dp (`file_list_toolbar_height`), tab row and
  breadcrumb 36 dp (`tab_layout_height`), file list rows 56 dp (`file_list_item_height`, only `file_item_list.xml`).
  Custom colour role `APP_BAR` ("Top bar", `CoordinatorAppBarLayout.setCustomColor`, no resources to override, so it is
  applied by `FileListFragment`): one colour for toolbar, tabs and breadcrumb, lift-on-scroll switched off for it. Without
  it, the lifted bar takes Material's `colorSurfaceContainer`, the same family as the drawer panel. Text on the bar is not
  adjusted to the colour.
- Shipped colours (owner, 2026-12-19): `CustomColors.defaults` holds the owner's dark-theme colours, used while a key has
  never been stored; "Auto" is stored as empty and stays generated; "Reset all colors" removes the keys, so it brings
  these defaults back, not the generated colours. Light theme has none. The date format default
  (`dd-MMM-yy HH:mm:ss`) was already the owner's.
- File type icons (owner, 2026-12-19): the 22 `res/drawable/file_*_icon.xml` are converted Arcticons (CC BY-SA 4.0; the
  header of each file names the source icon). 48x48 viewport, stroke 1.5, round caps, stroke colour `@color/file_icon_grey`.
  They are strokes, not fills, so anything that tints them must tint the stroke. Slots without a fitting Arcticon use
  the closest app icon (apk = `android`, certificate = `key`; word/excel/powerpoint, docs, sheets and slides are the
  look-alikes of those apps' logos). `file_directory_thumbnail` and the 24 dp toolbar icons are unchanged. In the list, `iconImage` is 40 dp (`large_icon_size`) like the thumbnails, so built-in icons and previews match; the grid's small corner icon stays 24 dp. Credit in
  README.md and in the About screen's first card, at the bottom (`arcticonsLayout`, with "made by tommahu and Claude").
- More file types (owner, 2026-12-19): `MimeTypeIcon` has DISK_IMAGE, CONFIG, DATABASE, TORRENT and SUBTITLE on top of
  the 22. Adding a type needs the enum entry, a `when` branch in `MimeTypeNameExtensions.kt`, a `file_type_name_*` string
  in `values/mime_types.xml` (the `values-*` copies are not translated) and MIME mappings; extensions Android does not
  know (`srt`, `torrent`, `db`, `iso`, `img`, `toml`...) are in `extensionToMimeTypeOverrideMap`. The subtitle
  icon is drawn by hand (no Arcticons credit needed); the config icon is the same Arcticons `file_code` as the code icon
  (owner's choice, the type keeps its own name); the other three are converted Arcticons. Folders: the owner's own design (third version 2026-12-20 from `Matriarch_Folder3`: no frame or back band, sheet behind a front panel with a round notch, outline 13 units; `art/matriarch_folder_icon.svg`, `file_directory_icon.xml`, 968 unit viewport, fixed colours except the front panel, which is `?attr/colorFolder`; the rounded-square version is in `art/backup/folder-icon-v2/`); `file_directory_thumbnail` (grid) still the old one.
- File associations (owner request 2026-12-19; `associations/`, Settings > File associations): rules stored as JSON in
  `Settings.FILE_ASSOCIATIONS` (`FileAssociations`, cached by the raw string): extensions, optional icon spec (the
  bookmark icon specs plus `type:<MimeTypeIcon>`; `BookmarkIcons.release` also checks the rules before deleting an
  imported file), optional MIME override (checked first in `MimeType.guessFromExtension`; the original logic is
  `guessFromExtensionBuiltIn`), optional app package (`applyApp`, only for a plain open: the chooser, archive paths and
  the APK/folder/checksum special cases in `FileListFragment.openFile` come first). The icon is applied in
  `FileListAdapter` for files, not folders. The picker is `BookmarkIconPickerActivity` with `FileTypesContract`. The
  read-only built-in list is derived at runtime (`builtInExtensionsByIcon`: a hand-written list of common extensions
  plus what Android reports, grouped through `guessFromExtensionBuiltIn`), so it is approximate. The manifest
  `<queries>` has VIEW `*/*` intents (plain, `content` and `file` scheme: most viewers declare a scheme, which the plain one
  does not match) so that the app chooser can list apps; the chooser queries with sample `content://` and `file://` URIs
  for the same reason. The screen has a search (extensions, types, app names, built-in group names). Not applied to the grid's corner icon,
  the file job conflict dialog or the properties screen.
- Text editor (owner request 2026-12-20; `associations/TextEditor.kt`, `settings/TextEditorPreference.kt`, Settings > Behavior > Text editor,
  `Settings.TEXT_EDITOR` = package or empty for automatic): automatic picks the first installed of QuickEdit Pro
  `com.rhmsoft.edit.pro` / `com.rhmsoft.edit` (the owner uses Pro, "QuickEdit+"). A tap on a `text/plain` file, or on a file of no known
  type whose first 8 KiB look like text (no NUL, <2% control characters, `looksLikeText`, read on IO), opens it in that app
  unless a File associations rule names an app for the extension. The item menu has "Edit" above "Open with" for regular files of
  text-like or unknown type (`isEditable`, a type guess only: no content read per row), not in archives or pickers; it sends
  ACTION_EDIT with `text/plain`. The manifest `<queries>` lists the two packages and EDIT intents. Not covered: text-like types
  such as html/xml/json still open in their own app on a tap.
- Rename icon (owner, 2026-12-23): `rename_icon_control_normal_24dp` is an own drawing, "Ab" and a text cursor (strokes), chosen over the pencil so that it is not mistaken for Edit (`edit_icon`).
- Sort menu (owner request 2026-12-19, after MiXplorer; reworked 2026-12-23): `action_view_sort` holds eight single-choice items (by + order,
  `sort_*_icon_control_normal_24dp` drawn by hand; titles "Filenames A > Z", "Smallest", "Oldest", "Latest", "Extensions A > Z"...), two checkables (folders first,
  show hidden files) and three radios (`SortScope`, `FileSortOptionsLiveData`): "Only for this tab" is always the one selected and takes every sort change (`TrailData.sortOverride`,
  in memory, kept while the tab lives, applied to every folder in it; it beats a folder exception), so a one-off sort never changes a saved default. "Only
  for this folder" (`PathSettings`, remembered) and "Default for all folders" (`Settings.FILE_LIST_SORT_OPTIONS`) are actions: they save the options shown
  now (also clearing the tab override; "all folders" removes this folder's exception) and the radio returns to "this tab". Settings > Behavior > "File and folders sort rules" (`SortRulesPreference`) resets everything after a confirmation: clears the `<prefs>_path` file (all folder exceptions and view types) and sets the default to name A-Z, folders first; open tabs' overrides stay. To change a saved default: sort
  the tab as wanted, then pick the radio. The toolbar's sort icon
  is the icon of the current rule. List/grid items are removed and `FileListFragment` forces `FileViewType.LIST` (grid code and the saved view type stay, so
  that grid can come back); the grid layout is untested since.
- Breadcrumb long-press menu (owner request 2026-12-19): copy path, open in new tab, open in new split view tab
  (`openInNewSplitTab`: opens the split view with that folder if closed, else adds a tab to the other pane), set as
  startup folder (writes `Settings.FILE_LIST_DEFAULT_DIRECTORY`, the same as Settings > Default directory), add to
  bookmarks; all with icons (`setForceShowIcon`). "Open in new window" is gone from it (still in the overflow menu). The entry for File associations is in
  Settings > Behavior, last.
- Trash (owner request 2026-12-19; `trash/Trash.kt`, `TrashFileJob.kt`, `TrashActivity.kt`, drawer item "Trash", below the bookmarks and followed by a separator): Android has no
  trash for general files, so each storage volume gets a hidden `.matriarch-trash` (with `.nomedia`); an item is
  renamed into `<id>/<name>` and described by `<id>.json` (original path, time, size; written first, deleted first).
  Only local paths on a mounted volume can be trashed (not remote storage, archives, root-only paths, the trash itself
  or a folder containing it); the delete dialog (`ConfirmDeleteFilesDialogFragment`) lists the files in a scrolling
  list and has a "Permanent deletion" checkbox (ticked and disabled when something can't be trashed). Default is
  trash. Restore never overwrites (" (1)" is added), recreating the folder if needed. `Settings.TRASH_RETENTION_DAYS`
  (default 45, 0 = never) is applied at app start (`purgeExpiredTrash` in `AppInitializers.kt`). The image viewer's
  own delete is not covered. The app uses `java8.nio.file`, not `java.nio.file`.
- pCloud (owner request 2026-12-19; `provider/pcloud/`, `storage/PCloudAccount.kt`, `PCloudSignIn*.kt`,
  `PCloudRedirectActivity.kt`): native storage, scheme `pcloud://<userId>@<api host>/path`, "Add storage > pCloud". Sign-in
  is pCloud's OAuth 2.0 "token" flow in the browser (client id `IAcczVD5D0Y` in `PCloudSignIn`, "Allow implicit grant").
  Two redirect URIs must be registered in the owner's pCloud app: `http://localhost:38257/pcloud` (first choice: pCloud
  answers a custom-scheme redirect with a plain link, which the owner's browser does not hand to apps, so for a few
  minutes the app listens on 127.0.0.1:38257 and serves a page whose script posts the fragment back) under `PCloudSignInService`, a short foreground
  service: without it Samsung's freezer froze the app ~20 s into the sign-in on the SM-X946B and closed the socket,
  so the browser got "connection refused" (found 2026-12-19; the phone was not frozen in time) and
  `io.matriarch.files://pcloud` (fallback, `PCloudRedirectActivity`); the client secret is not
  used and must never be put in the code. The token comes back in the URL fragment with `hostname` (only
  api.pcloud.com or eapi.pcloud.com are accepted) and `uid`, is checked against a random `state`, and is kept in
  `PCloudAccount` in `Settings.STORAGES` (no expiry). The client (`PCloudClient`) is path-based (`listfolder`, `stat`,
  `getfilelink` + range GET, `uploadfile` multipart, `renamefile/folder`, `copyfile`, `createfolder`, `deletefile/folder`);
  `PCloudAuthority` (host + user id) is what a path carries, not the token. Writes cannot be partial or streamed: output goes
  to a temp file in the cache dir that is uploaded on close (so copy progress covers only the first half of an upload).
  The "Add storage" list has an icon per entry (`add_storage_*_icon_control_normal_24dp`, `StorageType` in `AddStorageDialogFragment`).
  Thumbnails (owner, 2026-12-19, always on, independent of "Read remote files for thumbnail"): images and videos get
  pCloud's own `getthumblink` thumbnail (`PCloudClient.getThumbnail`, size in multiples of 4, used by
  `PathAttributesFetcher` and `FileItem.supportsThumbnail`); one API call plus one small GET per item, no batching
  yet (`getthumbslinks` needs file ids); documents and PDFs get none.
  Folder copy = create the folder (the job copies the children). `setTimes` is ignored (no API). Provider read via
  `listfolder` fills `entryCache` so attribute reads do not call the server again. No trash, quota or file store yet.
- Selection menu (owner request 2026-12-19): in selection mode the count is a circled number (`selectionCounter` in the
  overlay toolbar of `file_list_fragment_app_bar_include.xml`, no plain title) and tapping it opens select all / none /
  invert / by extension (`FileListFragment.showSelectionMenu`). Not tappable in a picker that takes one file. The
  overflow "Select all" stays. A long press on an item selects it also while selecting (upstream opened the file). With exactly one file selected the overflow menu (`file_list_select.xml`) also has the row menu's single-file entries (open parent folder, edit, open with, rename, copy path, bookmark, shortcut, properties; owner 2026-12-22).
- minSdk is 24 (raised from 23 on 2026-12-19) because mina-core 2.1.4+, which fixes its critical vulnerabilities, needs API 24.
- Credential security (owner request 2026-12-19; `security/`): the stored servers (`Settings.STORAGES`: passwords, private
  keys, passphrases, pCloud tokens) are one value encrypted with an AES-256-GCM key in the Android Keystore
  (`SecretBox`; see "Master key" below; a value without a prefix is read as the old plain Base64 and rewritten encrypted) and
  live in their own settings file `<applicationId>_preferences_secure.xml` (`Settings.SECURE_FILE_SUFFIX`), excluded
  from backups by `res/xml/backup_rules.xml` and `data_extraction_rules.xml` (the file name is hardcoded there).
  `migrateStoragesToSecureFile` moves the old default-file value at every start (an older build would see no
  servers after that). Settings > "Require fingerprint" (`CredentialGate`, default ON where the phone has a screen lock or
  fingerprint; strong biometrics, plus the screen lock from Android 11; once per app start, no timer): the clients call `Authenticator.ensureAccess` before every use of a connection (also pooled
  ones; WebDAV and pCloud ask per request through their authenticators), which calls `ensureUnlocked()` on the
  background thread and asks through
  `UserPrompt` and the transparent `PromptActivity` (needs the app in the foreground, one question at a time);
  `createEditIntent()` of the server types goes through `CredentialGate.protect`; turning the setting on or off needs the
  fingerprint. Root can still read the master key from the process's memory once unlocked. SFTP: "ask for the
  passphrase each time" (`SftpPassphrases`, ids in `Settings.SFTP_ASK_PASSPHRASE`; the passphrase is not stored, kept in
  memory 30 minutes). SFTP host keys (`provider/sftp/client/HostKeyStore.kt`, `filesDir/ssh_known_hosts.json`): trust on
  first use with a SHA-256 fingerprint prompt, a changed key is refused unless trusted after a warning. The built-in FTP
  server's password (`Settings.FTP_SERVER_PASSWORD`, `EncryptedStringSettingLiveData`, `PasswordPreference`) is encrypted
  with the same key but stays in the default file; if it cannot be decrypted a random value is used, never an empty
  password. Not covered: FTP/FTPS certificates, no screen to list or forget known SSH hosts.
- Master key (owner request 2026-12-21, 0.0.58; `security/MasterKey.kt`, `SecretBox.kt`, `SecretMigration.kt`): the owner pointed out that the
  fingerprint released no key. Now everything secret is encrypted (`enc2:`) under one random 32-byte master key kept in
  `filesDir/master_key` (excluded from backups), wrapped either `auth:` by a hardware Keystore key
  (`matriarch_master_auth_key`: user authentication required for every use, `setUserAuthenticationParameters(0, strong
  biometric | device credential)` from API 30, per-operation fingerprint before; not invalidated by new enrolments) or
  `plain:` by the old no-auth key (`matriarch_storage_key`, "Require fingerprint" off or no screen lock). The prompt is a
  `BiometricPrompt` with a `CryptoObject` (`CredentialGate.authenticate`): it unwraps the master key into memory once per
  process start (or, the first time, wraps it). Turning the setting off or on only rewraps the master key; the data stays.
  First start of 0.0.58: a plain master key is made silently and `SecretMigration` rewrites every `enc1:` value (the two
  settings files, SFTP host keys, `rclone_config_key`); the first fingerprint then wraps it with the hardware key and
  deletes the old key if nothing is left under it. Locked (auth-wrapped, not unwrapped): `SecretBox` throws
  `CredentialsLockedException`; `FileListActivity` restores and shows nothing until the prompt (cancel = closes);
  encrypted `SettingLiveData`s refuse writes while locked (else the shown defaults would overwrite the stored value) and
  reload when `MasterKey` unlocks; `SftpHostKeys` never regenerates keys because of a lock; the SFTP server asks first.
  Not covered: a locked app cannot start the FTP server with its password (a random one is used). If the screen lock is
  removed Android deletes the hardware key and the secrets are lost (re-enter the servers). Not tested on API < 30.
- Rclone config encryption (0.0.58; `rclone/RcloneConfigCrypto.kt`, `RcloneConfigKey.kt`): `rclone.conf` is stored in
  rclone's own encrypted format (header, then base64 of nonce(24) + XSalsa20-Poly1305 secretbox, key = SHA-256 of
  "[password][rclone-config]", BouncyCastle) with a random password in `filesDir/rclone_config_key` (SecretBox-encrypted).
  rclone is unlocked after the library loads with the rc call `config/unlock` (an env variable set after the process
  started does not reach Go: tried first, gave "Failed to read line: EOF") after `options/set AskPassword=false`, so rclone
  saves refreshed tokens encrypted. `RcloneConfig.protectFile` (at app start and before loading) encrypts an old plain file,
  overwrites it with zeros and swaps; an interrupted run is finished at the next start. All reads/writes of the editor,
  import, duplicate and delete go through `readText`/`writeEncrypted`. The editor and wizard use `FLAG_SECURE`; the editor's
  subtitle says whether the file is stored encrypted. Unit tests (`RcloneConfigCryptoTest`) use a file made by rclone's
  own `config.Encrypt` (`app/src/test/resources/rclone/sample.enc`, password `p4ss-W0rd_test`) and a Kotlin-made file was
  decrypted by rclone's Go code. Wipes (zeroing, then delete) are best effort on flash storage.
- pCloud temp files and two phases (0.0.58; `provider/pcloud/PCloudTempFiles.kt`, `provider/common/DeferredUploadProgress.kt`,
  `TransferPhase.kt`): writes to pCloud go to `noBackupFilesDir/pcloud-upload/` (not the cache, which Android may empty),
  are zeroed and deleted on success, failure and cancel, and the folder (and the old `cache/pcloud-upload*`) is swept at app
  start. A cancelled or failed copy does not upload (`checkMayUpload`: interrupted thread or aborted `DeferredUploadProgress`
  throws `InterruptedIOException`). The job total counts cache and upload as halves (`DeferredUploadProgress`, upload bytes
  counted by `ProgressRequestBody`, every 250 ms); the notification shows "Phase 1: Caching" and "Phase 2: Copying" each from
  0 to 100% with its own speed (`TransferPhase` thread-local, `TransferInfo.onPhase`; the old 563 MB/s figure was the write
  to the temp file). Verification and "upload again" (owner request 2026-12-21; `PCloudUploadJournal`, `PCloudUploadPrompt`,
  `UploadCachedFilesJob`): pCloud has NO documented resumable upload (checked docs.pcloud.com 2026-12-21: only `uploadfile`,
  one request with `nopartial`; `uploadprogress` is observation only; `upload_create/upload_write/upload_save` and the
  `file_open/file_write` descriptor methods are not in the docs; an earlier claim in this project that they exist was
  wrong). So: every upload sends a SHA-1 computed over the bytes written to the connection (`UploadRequestBody`), is
  compared with the cache's SHA-1 (taken while phase 1 wrote it, or by a read pass if the writes were not sequential),
  and then with `checksumfile` (`sha1` is documented for both API hosts; `md5` only api, `sha256` only eapi); a
  difference throws (the failed copy deletes the target). Before phase 2 starts the complete cache file is entered in
  `pcloud-upload/journal.txt`; the entry is removed on success, error or cancel, so only a kill leaves it. At start the sweep keeps
  files of valid entries (file whole, younger than 7 days) and wipes the rest; `FileListActivity.showContent` (fresh start,
  after unlock) shows the dialog: Upload again (sends the whole file again, checks the cache's SHA-1 first, no phase 1, a
  failure keeps the cache for another try) / Discard (wipes) / Later. Not done: truncated files on other remotes
  (rclone/Drive can leave a finished-looking one), verification for other storages, resuming mid-upload (impossible
  with pCloud's documented API).
  Local safe copies: `provider/linux/PartFileJournal.kt` records each `.matriarch-<hex>.part` path in
  `noBackupFilesDir/active_part_files` before creating it and removes it when done; the start-up sweep wipes what is listed
  (only names of that pattern). Copies run in the root process are not recorded.
- Dates of copies to pCloud and WebDAV (2026-12-21; `provider/common/SourceTimes.kt`): `Client.setLastModifiedTime` (WebDAV PROPPATCH
  of getlastmodified) has been disabled since upstream (`if (true) return`), and rclone's server answers it with 403
  `cannot-modify-protected-property` (tested with a local `rclone serve webdav`); pCloud has no call to set a date. Both
  take the date on the upload instead: pCloud `uploadfile` `mtime`, WebDAV `X-OC-Mtime` on the PUT (tested: rclone
  honours it, a plain PUT gets "now"). `ForeignCopyMove` sets `SourceTimes.lastModified` around opening, writing and
  closing the target and `PCloudClient.upload` / `putCompat` read it. Not tested on a device. Explained and fixed 2026-12-21 (the 01-Jan-70 dates on Drive remotes): dav4jvm's own `getlastmodified` parser failed on every Monday on the SM-X946B (the server's dates were fine, checked by dumping the raw PROPFIND answer), so those entries fell back to the epoch; `webdav/client/LastModifiedFactory.kt`, registered in `Client`, replaces it (weekday ignored) and was confirmed on the tablet. `WebDavFileAttributes` still logs "WebDAV: no usable getlastmodified" if a date cannot be read.
- File job pause and notifications (0.0.58; `FileJob.setPaused`/`waitWhilePaused`, `pausePoint` in `FileJobs.kt`): jobs with byte progress
  have Pause/Resume next to Cancel (`FileJobReceiver`); the thread holds at its next progress report (200 ms), paused time is
  left out of the speeds. A long pause in the middle of a remote upload can drop the connection. Exit cancels all notifications
  and the start-up removes leftover `file_job` channel notifications (a killed process cannot). `FileJobService` is
  `START_NOT_STICKY` and stops itself (removing the foreground state) when the system restarts it with a null intent: a sticky
  restart after Exit brought back a foreground notification with no job behind it, which no app-side `cancel` can remove
  (foreground-flagged notifications ignore it) and whose Resume button did nothing (found 2026-12-21 with `dumpsys activity services`).
- Updated 2026-12-19 and still to be tested on a device (owner deferred): SMBJ 0.15.0 (anonymous/guest SMB login was
  broken in 0.12-0.14, issue 792; if it fails again go back to 0.11.5 and add it to `pinnedDependencies`) and libsu 6.0.0
  (root mode, `LibSuFileServiceLauncher`). LicensesDialog 2.2.0 and the dependency icon were tested.
- Replaced 2026-12-19: Insetter (abandoned; `util/WindowInsetsExtensions.kt`, same name and meaning as its
  `applySystemWindowInsetsToPadding`, used once in the image viewer) and slf4j-android 1.7.36 (could not bind to SLF4J 2)
  by `uk.uuid.slf4j:slf4j-android:2.0.20-0`. R8 turns its ServiceLoader into a direct reference, so there is no
  `META-INF/services` file in the APK; check logcat for "SLF4J:" warnings after changing it.
- Removed 2026-12-19 as no longer needed: ForegroundCompat (views have `foreground` since API 23, so the `Foreground*`
  layout classes are plain `LinearLayout`/`TextView`/`ImageButton`; `compat/ViewCompat.kt` keeps the `foregroundCompat`
  names) and SystemUiHelper (`ui/ImmersiveHelper.kt`, WindowInsetsControllerCompat; the image viewer's bars are hidden
  and shown through it, and it finds out about the bars through the insets of the fragment root).
- `dependencyNotes` in `app/build.gradle` (key `group:name` to text) go into `assets/dependencies.json` as `note` and
  show in the details of the Software dependencies screen: what an old library is for, what could replace it, effort.
  Materialshadowninepatch and advrecyclerview were replaced by `ItemTouchHelper` (`ui/ReorderTouchCallback.kt`: the
  drag starts when the handle is touched, the adapter's list is rearranged while dragging and the move is saved once, on
  drop; the lifted row gets a surface background for its elevation shadow; used by the bookmark and storage lists). simplemenu-preference was replaced by plain `ListPreference` (a dialog list instead of the dropdown popup; `RootStrategyPreference`
  asks its "jobs are running" question first through `isAskingToConfirm`). speed-dial was replaced by a plain Material `FloatingActionButton` (`addButton`; the speed dial already had only
  the one [+] action). Add button (owner request 2026-12-19; Settings > Interface > Add button, `AddButtonActivity`,
  `res/xml/add_button.xml`, `ui/AddButtonStyle.kt`): shape (circle, rounded, soft, cut corners: relative corner sizes),
  size (40/56/72/96 dp, icon scales) as `Settings.ADD_BUTTON_SHAPE`/`ADD_BUTTON_SIZE` strings, and colour as the custom
  colour role `ADD_BUTTON` (dark and light, empty = Auto = colorSecondaryContainer, i.e. follows the highlight colour;
  icon colour picked for readability). Position (`Settings.ADD_BUTTON_POSITION`,
  `AddButtonPositionActivity`): "default" or `corner,dx,dy` (`tl|tr|bl|br`, dp from that corner's two edges; default =
  bottom right 16/16, as measured on the old speed dial). Placed by gravity and margins in the pane container (clamped
  when a pane is too small); `AddButtonStyle.applyPosition` re-checks after every layout of the container (padding-only
  changes included: the keyboard hands its room back as padding) and only writes layout params when they differ.
  `hold`/`release` pin the button while the create dialog is open (the keyboard changes the container's padding or
  height and a bottom-anchored button would rise; fixed 2026-12-19 after the owner reported it). The position screen is a
  stand-in list (with a 124 dp header, since the container starts at the top of the toolbar) with the button to drag,
  four corner chips and two number boxes with -/+ (dp); drag, chips and boxes stay in sync and save at once; the
  nearest corner is chosen while dragging; "Reset position" restores the default. preferencex was replaced by plain `androidx.preference` (2026-12-19): `ui/PreferenceFragmentCompat.kt` is the base of the
  settings screens (list preferences get the Material dialog, custom dialogs are registered with `registerDialog` and
  made by a factory, no reflection; `PreferenceActivityResultListener` is ours, used by `PathPreference`), the text
  preferences extend `androidx.preference.EditTextPreference` (input type through `setOnBindEditTextListener`), and the
  XML tags `PreferenceCategory` and `SwitchPreferenceCompat` now resolve to the androidx classes. No abandoned library
  is left in `dependencyNotes`.
- Dependency constraints (2026-12-19): Gradle picks the lowest version libraries ask for, leaving transitive AndroidX, okhttp, okio and others years behind. The `constraints` block at the top of `dependencies` in `app/build.gradle` raises them to the newest stable release; the Software dependencies screen shows what is behind again. `pinnedDependencies` must be a map (`[:]`); `[]` is a list and gave every library a bogus pin ("Held back"). Held back means pinned on purpose. Remove a constraint if it ever conflicts.
- Final release status (2026-12-19): `finalReleases` in `app/build.gradle` (key `group:name` to reason, into `dependencies.json` as `final`) marks a library nobody has published for 3 years as complete, not abandoned: status `FINAL` (grey, not a warning, hidden by "Hide up to date"); a library that moved to another name stays Obsolete. A newly stale library without an entry shows as Obsolete until someone decides.
- File servers and SFTP server (owner request 2026-12-19; `sftpserver/`): the drawer's "File servers" (`FileServersActivity`,
  `res/xml/file_servers.xml`) leads to two own setup pages, "FTP server" (unchanged) and "SFTP server" (`SftpServerActivity`,
  `res/xml/sftp_server.xml`). SSH is Apache MINA SSHD 3.0.0-M8 (`sshd-core` + `sshd-mina`; MINA, not NIO.2, as I/O service so
  that API 24 works), but its SFTP module is not used (it needs `java.nio.file`): `SftpSubsystem.kt` is our own SFTP v3 over the
  `java8.nio.file` providers (local, root, remote and archive paths work), `posix-rename@openssh.com` supported, permissions
  and ownership not applied, no symlink creation, a symlink inside the root is followed. Login by password, by authorized keys
  (`Settings.SFTP_SERVER_AUTHORIZED_KEYS`, one OpenSSH key per line, lines with options refused) or both; never anonymous, no
  shell, a failed login costs 1 s. Host keys (`SftpHostKeys`: ECDSA P-256 + RSA 3072, `filesDir/sftp_server_host_keys.json`,
  encrypted with `SecretBox`) are made on first start; the page shows their SHA-256 fingerprints and can delete them. Port 2222,
  own service/notification (`NotificationIds.SFTP_SERVER`, channel registered in `AppInitializers`) and receiver, no tile yet.
  R8 needs `-keep interface org.apache.sshd.**` (SSHD makes `Proxy`s of its listener interfaces) and
  `PathUtils.setUserHomeFolderResolver` (Android has no home folder). Tested 2026-12-19 on the SM-S918B with OpenSSH `sftp`: key
  and password login, wrong password/key/user refused, shell refused, mkdir/put/get/rename/rm/rmdir, read-only mode, 50 MB each
  way in 1.8 s with identical checksums. Not tested: other clients (FileZilla, WinSCP), IPv6, API 24-25.
- SFTP speed (owner request 2026-12-20, 0.0.44-0.0.46; measured between the SM-S918B phone, the SM-X946B tablet, a wired
  workstation and a Wi-Fi 6 laptop, Turris Omnia/OpenWrt router): SSHJ's `RemoteFile.write` waits for the server's answer
  to every request, so uploads ran at one 8 KiB request per round trip (1.5 MB/s). `provider/sftp/client/FileByteChannel.kt`
  now sends writes as 32 KiB requests, 64 in flight (`RemoteFileAccessor.asyncWrite`, answers checked in order and all
  awaited before truncate, size and close; an error shows on a later write or on close) and asks for each 1 MiB read-ahead
  block as 32 parallel 32 KiB reads, joined in order (the first short answer ends the block). Results to the workstation:
  upload 1.5 -> 57 MB/s, download 14 -> 50 MB/s. `SftpSubsystem` (0.0.45) reads file data straight into the DATA packet
  (one reused buffer per session), writes from a view of the request buffer, reuses the request buffer and writes each
  reply once; the phone server's garbage collection went from 37% to 4% of a core and tablet-from-phone from 14.5 to
  24.6 MB/s. Requests are still handled one at a time. Checked by sha256 over an 18 GB download from the phone server
  (0.0.45); the server's write path (uploads to it) has NOT been compared by checksum yet. Plain copy chunks are still
  8 KiB (`InputStream.copyTo`); a user setting for the chunk size was dropped as not needed.
  Between two Wi-Fi devices the limit is the radios: a transfer crosses the air twice, so its speed is about
  1 / (1/uplink + 1/downlink) of the two devices' one-hop speeds (laptop 105 MB/s each way, tablet up to 105 up and 96
  down, phone 60 up and 76-87 down, measured with iperf3 to the wired workstation); this reproduces the laptop numbers
  (52 and 40 MB/s) and leaves 20-35% for SSH and the channel. Short tests mislead: the links ramp up for several
  seconds. TDLS: Android devices on one access point set up a direct link between each other, which was about 8 times
  slower than going through the router (2.7 vs 22-26 MB/s) and never showed on the router (`tcpdump -i phy0-ap0`);
  `uci set wireless.default_radio0.tdls_prohibit=1; uci commit wireless; wifi reload` on the router fixed it. The SFTP
  server page has a "Tips" entry saying so (English only). Not the cause, tested: Samsung sharing features, Bluetooth, MAC
  randomisation, Wi-Fi power saving (this Samsung has no setting), AP isolation (off). The channel width (HE80, with
  neighbouring 5 GHz networks) was never changed or tried.
- Rclone remotes (owner request 2026-12-21; `rclone/` build dir, `app/.../rclone/`, `storage/RcloneRemote.kt`, `AddRcloneRemoteDialog*`,
  "Add storage > Rclone remote", 0.0.52): no FUSE without root, so rclone runs as a library (`librclone.so`, Go c-shared, built by
  `rclone/build.sh` from the tag in `rclone/RCLONE_VERSION`; Go toolchain in `~/compile/rclone-spike/toolchain`, `GOPATH` and `GOMODCACHE`
  next to it; output in the gitignored `app/src/main/jniLibs/`, so run it before `assembleRelease` after a fresh checkout) and serves a remote with
  `serve/start` type webdav on `127.0.0.1:<port>` (38500-38999, random per remote) with a random password; the storage is a WebDAV path
  (`RcloneRemote.path`), so the WebDAV provider does everything else. Backends are the import list in `rclone/wrapper/librclone.go`
  (trimmed to ~35 common ones, 59 MB .so, APK 11 -> 30 MB; only arm64 built by default, `ABIS=` for more, other ABIs show "not included");
  `wrapper/jni.c` is the JNI shim (bytes in and out), `wrapper/reload.go` the rc call `matriarch/reloadconfig`. The library does not read
  `RCLONE_CONFIG` itself: `Rclone.ensureLoaded` sets HOME/TMPDIR/cache env before loading (Go reads the environment at load), then
  `config/setpath` and a reload. The server is started in `WebDavServerAuthenticator.prepare`, called from `Client.getClient` before the
  connection (the authenticator is a network interceptor, so it runs after connecting: too late). `RcloneService` (foreground, specialUse,
  Stop action) keeps the process alive and stops the servers after 15 idle minutes (a single request longer than that is not counted).
  Config: the user imports an `rclone.conf` made on a computer (`RcloneConfig`, merged by section name, encrypted configs refused) into
  `noBackupFilesDir/rclone/rclone.conf`, NOT encrypted (rclone rewrites OAuth tokens there). The file picker is launched from the dialog
  activity, not the fragment: the fragment's dialog did not come back after the picker. Tested 2026-12-21 on the SM-X946B with an `http`
  remote (listing works); NOT tested: real cloud remotes, uploads, large transfers, speed, the idle stop. Not done: sign-in inside the app,
  read-only option, thumbnails, upgrade check for rclone in the dependency screen. Config editor (0.0.53-0.0.54,
  `rclone/RcloneConfigEditorActivity.kt`, "Edit config" in the Add dialog, behind `CredentialGate`): the whole rclone.conf as text; Save runs
  `RcloneConfig.validate` (no encrypted file, every line `key = value` inside a section, every remote has a type, no duplicate names), writes
  it, reloads rclone and stops the servers so edits apply to the next request; "Add remote" lists the compiled-in backends from
  `config/providers` and inserts a stub with the required options; Import appends a file, Export writes the text. Tested 2026-12-21 on the
  SM-X946B (add remote, save, validation error, remote still opens after save). Wizard (0.0.55, `rclone/RcloneWizardActivity.kt`,
  "New remote…" first in the Add dialog's list): picks a backend from `config/providers`, builds the form from the option metadata
  (examples as dropdowns, passwords masked, bool as switch, advanced folded, s3-style `Provider` rules filter options), then runs
  `config/create` with `nonInteractive` and answers the returned questions in dialogs (`config/update` with `continue`, `state`,
  `result`). OAuth: rclone itself starts its server on 127.0.0.1:53682 and waits; a watcher thread polls rc `config/oauthstatus` for
  `authUrl` and opens it in the user's browser (rc `config/oauthstop` cancels); `RcloneServers.hold()` keeps `RcloneService` alive
  meanwhile. A failed or cancelled create deletes the half-made remote. Tested 2026-12-21 (0.0.56) on the SM-X946B with Google Drive (own Desktop-app OAuth client): browser sign-in, Shared Drive question,
  listing, opening files (streamed through `FileProvider` proxy descriptors), upload and deletion all work. 0.0.55's question dialogs were broken (a message plus `setItems`
  shows no list; `android.R.string.yes`/`no` read "OK"/"Cancel"), fixed in 0.0.56 with a bool dialog of own Yes/No buttons and a list view. Speed
  (2026-12-21, 0.0.56, SM-X946B on Wi-Fi, Google Drive, copy in the app, bytes counted from `/proc/net/dev` `wlan0` once a second by a loop
  running on the tablet via adb; the host cannot read the server's random password): 300 MB random file up 22.5 MB/s (13 s), down 61.5 MB/s
  (peak 90); 3 GB Linux Mint ISO up 25.2 MB/s (121 s, steady, peak 35), down 37.0 MB/s (86 s, peak 62). Both files came back with identical
  sha256. The tablet's Wi-Fi does 105 up / 96 down in iperf3, so the limit is Drive or rclone, not the radio; chunk size and parallelism
  (`drive_chunk_size`, `--transfers`) were not tried. Not tested: other providers. The test storage "dl" (http remote to downloads.rclone.org)
  may still be on the tablet.
- Rclone remote management (owner request 2026-12-21, 0.0.57; `AddRcloneRemoteDialogFragment.kt`, `rclone_remote_item.xml`): each remote row in
  Add storage > Rclone remote has edit configuration (opens `RcloneConfigEditorActivity` at that `[section]`, `EXTRA_REMOTE`), duplicate and delete
  buttons; a tap still adds the remote as a storage. The long-press edit dialog of a storage has an "Edit configuration" button too. Delete
  removes the section (and so its token) from rclone.conf and, after a warning that names them, the storages that use it (a storage's own
  Remove leaves the section in the config). Duplicate copies the section under a new name (`RcloneConfig.duplicate`); "Sign in with another
  account" (only offered for remotes with a `token`) leaves the `token` out and starts `RcloneWizardActivity` in reconnect mode
  (`EXTRA_RECONNECT_NAME`: `config/update` with `config_refresh_token=true`, the same as `rclone config reconnect`; the copy is deleted again if
  the sign-in fails). The second-account sign-in is NOT tested (needs a second account). Each remote of an OAuth type (`OAUTH_TYPES` in the dialog) has a "Sign in again" button (2026-12-21, for a remote imported without its token) that starts the same reconnect flow on the remote itself; not tested on a device. Findings, Google Drive, SM-X946B, 2026-12-21: a 3 GB
  upload completes intact with the default chunk size (25 and 44 MB/s in two runs: Drive's speed varies a lot, so one run proves little), download
  37 MB/s. One upload with `chunk_size = 128M` in the remote's section stalled at ~2.4 GB with no error; killing the app then left a file
  on Drive that was exactly the first 2,457,527,805 bytes of the source (hash found by hashing every prefix), i.e. rclone commits what it has
  received when the PUT ends early. So: an aborted upload can leave a truncated file that looks finished, and copies to remote storage are still
  not verified (not even by size). rclone's log is not readable (its stderr goes nowhere); a log file would help. `chunk_size` is left at the
  default. Not done: size check after remote copies, rclone log file.
- Exit (owner request 2026-12-21; `navigation/ExitHelper.kt`): drawer item after About, and a back press at the top of the first pane outside a
  picker (a callback registered first in `FileListFragment`, so everything else takes the press before it), both ask first; the dialog warns about
  running file jobs ("Exit anyway"). Exit = `finishAndRemoveTask` and, 500 ms later, `Process.killProcess`, which stops rclone and the file servers
  too.
- Verify checksum dialog (owner request 2026-12-21; `ChecksumVerifyDialogFragment.kt`, `ChecksumVerifyViewModel.kt`, `checksum_verify_item.xml`):
  tapping a checksum file lists its entries without hashing; each has a tick box, the hash, a copy button and a check-this-file button, and the
  Verify button at the top (Stop while running) checks the ticked ones. A differing file shows the computed hash.
- Transfer speed (owner request 2026-12-21; `TransferInfo.speedText` in `FileJobs.kt`): the notification of jobs that report a size shows
  "now" (last 5 s) and "avg" speed as sub text, from the bytes the job counts, so it is the same for every storage. Local safe copies count copy
  and verify as halves, so their figure is the combined one. Not shown for jobs that count files only.
- Software dependencies (owner request 2026-12-19; `dependencies/`, drawer item above "About", `DependenciesActivity`): the
  list of compiled-in libraries (`assets/dependencies.json`, group, name, version, direct, pin reason) is generated by the
  Gradle task `generateDependencyList` at the end of `app/build.gradle` from `releaseRuntimeClasspath`; versions held
  back on purpose go into its `pinnedDependencies` map with the reason (shown on the screen, they do not raise the
  warning). `DependencyChecker` asks `maven-metadata.xml` of Google, Maven Central and JitPack for the newest stable
  version (pre-releases only if the built one is one; guava's `-android` flavour kept), the newest POM of direct
  dependencies for `<relocation>`, and OSV (`api.osv.dev` querybatch + `vulns/<id>`) for vulnerabilities; status is
  vulnerable > obsolete (moved, or nothing published for 3 years) > update > held back > unknown (commit builds such as
  dav4jvm, or not found) > up to date. `DependencyCheck` keeps the result in `filesDir/dependency_check.json`; at app
  start it re-checks if older than a day (`Settings.DEPENDENCY_CHECK`, default on; only library names and versions
  leave the device). The drawer icon becomes the white, rounded warning triangle (tinted like the other drawer icons) while a
  library is vulnerable or has an unpinned update. Native components (2026-12-21: 7-Zip, rclone, libarchive; `nativeComponents` in `app/build.gradle`, group `native`, versions read from `sevenzip/SEVENZIP_VERSION` and `rclone/RCLONE_VERSION`, libarchive's hand-written) are compared with the latest GitHub release (`Dependency.githubRepo`, `DependencyChecker.lookUpGitHub`; only the repo name is sent; no OSV for them); libarchive's version is read from `libarchive/LIBARCHIVE_VERSION`. Not covered: code copied into the tree (dav4jvm sources, `libs/*.jar`), other native libraries,
  `coreLibraryDesugaring`, build plugins.
- Storage space and shortcut appearance (owner request 2026-12-21; `storage/StorageSpace.kt`, `navigation/StorageAppearanceDialog*.kt`,
  `NavigationItems.kt`): the drawer subtitle of network storages shows free/total space. `StorageSpace.peek` never blocks: it returns the
  cache and refreshes in the background (10 min if it worked, 2 min after a failure; `updates` makes the drawer rebuild). Sources:
  pCloud `userinfo` quota, WebDAV RFC 4331 `quota-available-bytes`/`quota-used-bytes` (`Client.getSpace`), SFTP `statvfs@openssh.com`,
  SMB `DiskShare.shareInformation` (not at the server root), rclone remotes through rc `operations/about` (rclone's WebDAV server
  sends no quota). FTP, document trees and shortcuts report nothing. A long press on any storage in the drawer opens the "Storage
  shortcut" dialog: icon (same picker and `BookmarkIcons` specs; stored in `Settings.BOOKMARK_ICONS` under the storage id, or for an SD
  card under `"volume:<uuid or path>".hashCode()`, so releasing imported icon files keeps working), name for SD cards only
  (`Settings.STORAGE_NAMES`; other storages are renamed in their own settings, reached by the dialog's "Settings..." button), and
  move up/down. SD cards are movable: `Settings.VOLUME_POSITIONS` holds each volume's absolute index among the drawer's storages
  (`storageEntries`, `moveStorageEntry`); moving two storages past each other swaps them in `Settings.STORAGES`. Tested on the
  SM-X946B (pCloud, SFTP, SMB, Drive, SD card). Not covered: hiding an SD card, free space for FTP.
- Drawer rows (owner request 2026-12-21, replaces the long-press dialog; `navigation/DrawerSwipeHelper.kt`, `DrawerReorderCallback.kt`,
  `NavigationListAdapter.kt`, `StorageAppearanceDialog*.kt`): swipe a storage, SD card or bookmark right and its actions slide in from the
  left (`navigation_item.xml`: `actionsLayout` moves with the row, so no opaque backing is needed): remove (trash, `NavigationItem.canRemove`;
  not for internal storage, root, SD cards; asks first through `Listener.confirmRemove`), amend (pencil: label and icon,
  `StorageAppearanceDialogFragment`; storages and SD cards keep the label in `Settings.STORAGE_NAMES`, which wins over the storage's own
  name, a bookmark in its own custom name; icon in `Settings.BOOKMARK_ICONS`) and setup (gear, `hasSetup`: the storage's own edit screen,
  or a bookmark's path through `EditBookmarkDirectoryDialogFragment.Args.pathOnly`). Swipe left stays the drawer's. The swipe is our own
  `OnItemTouchListener` (not ItemTouchHelper, which dismisses rows); the buttons start 20 dp in (`drawer_actions_start_padding`) because the
  system back gesture ate taps at the screen edge. TalkBack gets the same actions as custom actions. A long press drags a row within its group
  (`NavigationItem.dragGroup`: storages with SD cards, or bookmarks with their separators, which are real rows now, `SeparatorItem`, so two in
  a row both show); `saveDrawerOrder` writes `Settings.STORAGES`, `Settings.VOLUME_POSITIONS` (a card's index in its group) and
  `Settings.BOOKMARK_DIRECTORIES`. Tested on the
  SM-X946B by adb gestures and by the owner. (The peek hint and its setting were removed 2026-12-22.) Bookmark separators are still removed in Settings > Bookmarks.
- Usage ring (owner request 2026-12-21; `ui/UsageRingView.kt`, `NavigationListAdapter.bindUsageRing`, `settings/UsageRingPreferences.kt`, Settings
  top level): optional (`Settings.DRAWER_USAGE_RING`, default off) ring after each storage row, filled clockwise from the top as far as the
  space used, no track, the rounded whole percentage in the middle without a % sign. Text colour below the warning threshold, then the
  warning and critical colours; the highlighted row always takes the primary text colour (the warning colours are unreadable on the
  highlight). Thresholds and colors are editable on their own screen (owner 2026-12-22: the Settings row has a switch, tapping the title opens
  `UsageRingActivity`, `res/xml/usage_ring.xml`, like Grid lines via `SwitchScreenPreference`): warning from 75 % `#DFC187`, critical from 85 % `#AC5E5E`
  (`UsagePercentPreference` = `SliderValuePreference`, slider 1-100 plus a typed value; `UsageColorPreference` = the Colors screen's swatch and
  picker, hex field and palette, with a Reset button back to the default). Texts use "color", not "colour" (owner). `NavigationItem.getUsageFraction`: local paths by statfs, network storages through
  `StorageSpace.peek` (a failed query is retried after 2 minutes, but only when the row is bound again). The phone's own SFTP server
  answers `statvfs@openssh.com` for paths on the device (`SftpSubsystem.statvfs`), so a Matriarch SFTP storage shows space too; other
  Android SFTP servers usually do not. Tested on the SM-X946B against the SM-S918B.
- 7-Zip engine (owner request 2026-12-21; `sevenzip/`, `provider/archive/sevenzip/`, `archiver/ArchiveCreateOptions.kt`, `SplitSeekableChannel.kt`):
  7-Zip 26.06 (`sevenzip/SEVENZIP_VERSION`; LGPL 2.1+, BSD parts; compatible with GPL-3) is built by `sevenzip/build.sh` with its own
  makefile and `DISABLE_RAR=1` (all unRAR-restricted code removed; no RAR from it, libarchive still reads RAR) into
  `app/src/main/jniLibs/<abi>/lib7zip.so` plus our JNI bridge `libsevenzipjni.so` (`sevenzip/wrapper/sevenzip_jni.cpp`; gitignored output, so
  run it before `assembleRelease` after a fresh checkout; only arm64 by default, `ABIS=` for more; other ABIs fall back to libarchive through
  `SevenZipArchiveReader.isAvailable`). Reading: `ArchiveReader` routes by extension (7z, wim, swm, esd, squashfs, sqfs, cramfs, arj, chm, xar,
  dmg, `.7z.001`) to `SevenZipArchiveReader`; passwords through the existing `ArchivePasswordRequiredException` flow; a wrong 7z password is
  detected at the end of the data (no verifier), only header-encrypted archives fail early; per-file extraction from a solid archive decodes from
  the start. Multi-volume needs every volume beside the first. Writing: `SevenZipArchiveWriter` (zip, 7z; wim possible, not offered) with
  `ArchiveCreateOptions` (format, level, method, solid, password + zip encryption or 7z header encryption, volume size, verify); the zip and wim
  handlers seek their input, so sources must be seekable. Split volumes are cut in Kotlin (`SplitSeekableChannel`, `name.7z.001`, ...); 7-Zip's
  format library has no splitting. tar.gz/bz2/xz/zst are written by libarchive (`WriteArchive` takes a level). Remote targets are built in
  `noBackupFilesDir/archive-temp` (swept at start) and copied. Verify reads the new archive back (`SevenZipArchiveReader.verify`) and a failure
  deletes the archive. The dialog remembers its choices (`Settings.CREATE_ARCHIVE_OPTIONS`, never the password). `proguard-rules.pro` keeps the
  `sevenzip` package (JNI looks up methods by name). Host unit tests need `sevenzip/build-host.sh` and the fixtures from `make-test-fixtures.sh`
  (skipped otherwise). Routing added 2026-12-21: any `name.001` (also `.zip.001`; the bridge tries the Split format first for numbered volumes, because the zip reader would take the first volume for a whole archive), Info-ZIP split zips (`name.zip` with `name.z01` beside it, `SevenZipArchiveReader.isSplitZip`), iso, cab, vhd, vhdx, msi and `.exe` (NSIS is tried first by forced format "Nsis", else the PE reader). `ArchiveReader.readEntries`: 7-Zip-first formats fall back to libarchive (iso, cab) when 7-Zip fails; everything else is libarchive first and falls back to 7-Zip when libarchive fails other than for a password or cancel. Brotli `.br`: `archiver/BrotliArchiveReader.kt` (org.brotli:dec, pure Java, one entry named without `.br`, size shown as 0; `.tar.br` is not unpacked further). Host tests cover split zip (both kinds), ISO and Brotli; NSIS, CAB and SquashFS have no fixture (no tool to make them here). Not tested on a device yet. Not done: RAR passwords and multi-volume (needs the unRAR code, whose licence forbids it), (the About screen credits 7-Zip, `about_sevenzip_title`).
- libarchive build (owner request 2026-12-22): the Maven wrapper `me.zhanghai.android.libarchive:library` 1.1.7 (last release 2026-09-19) bundles
  libarchive 3.8.8, while 3.8.9-3.8.11 fix many out-of-bounds and use-after-free bugs in the readers (xar, iso9660, cab, zip, tar, pax, warc,
  cpio, uu). `libarchive/build.sh` builds the same wrapper from source (zhanghai/libarchive-android at the commit in `libarchive/WRAPPER_REF`,
  with its other bundled libraries as that commit pins them, which are newer than 1.1.7's) with the libarchive tag in
  `libarchive/LIBARCHIVE_VERSION` (3.8.12, 2026-12-22) into the git-ignored `libarchive/libarchive.aar`, which `app/build.gradle` uses through `files()`
  (so run it before `assembleRelease` after a fresh checkout, like `sevenzip/build.sh`). Same Java classes (`Archive`, `ArchiveEntry`,
  `ArchiveException`), so no app code changed. To update: change the tag, rebuild. Check after a build that archives still open (zip, tar, RAR,
  7z fallback). The wrapper is Apache-2.0, libarchive BSD; the About licences list no longer contains the wrapper's Maven entry (the Software
  dependencies screen has a native "libarchive" entry instead).
- Keyboard shortcuts (owner request 2026-12-22; `hotkeys/`, Settings > Keyboard shortcuts): `Hotkey` enum (command, default primary and secondary
  `Keystroke`), overrides as JSON in `Settings.HOTKEYS` (`Hotkeys`), master switch `Settings.HOTKEYS_ENABLED`. `FileListActivity.dispatchKeyEvent`
  looks the key up (skipped while an `EditText` has focus) and calls `FileListFragment.onHotkey`, which runs the command in the pane used last
  (`performHotkey`). The menus' `alphabeticShortcut`s were removed so that the switch really turns all of them off. Back/forward: `PathHistory`
  in `TrailData` (per tab, 100 entries, `navigateInHistory`). Delete and Shift+Delete both ask first (Shift ticks "Permanent deletion"). Ctrl+click
  toggles, Shift+click selects a range (`FileListAdapter`, modifiers read on touch down). A bare letter is refused as a shortcut. Undo/redo (`undo/UndoJournal.kt`, Ctrl+Z, Ctrl+Y or Ctrl+Shift+Z):
  in-memory stacks (50, lost when the process ends) of what rename, move and move-to-trash jobs did (`UndoAction`: Rename, Move, Trash, Restore;
  copy and create are NOT undoable on purpose). A job reports through `UndoJournal.record(action, undoMode)`; undoing starts the action's
  `reverseJobs()` with `FileJob.undoMode = UNDONE`, so what they report lands on the redo stack (and REDONE back on the undo stack); a new
  action clears redo. Trash undo restores through `RestoreTrashJob` (never overwrites, may add " (1)"). A move whose target name existed
  before the job is not recorded. Not tested on a device. Hotkey UI/dispatch not tested on API < 30. "Open in terminal" (`terminal/Terminal.kt`) uses Termux `RUN_COMMAND` (needs
  `allow-external-apps = true`); the "Go up" menu item is gone, the Refresh item is hidden.
- Grid lines (owner request 2026-12-22; `filelist/GridLines.kt`, `GridLinesDecoration.kt`, `GridLinesPreviewView.kt`, `settings/GridLinesPreference.kt`,
  `GridLinesActivity.kt`, `GridColorPreference.kt`, `res/xml/grid_lines.xml`): Settings > Interface > Grid lines is a row with a switch
  (`Settings.GRID_ENABLED`, default ON); tapping its title opens the screen with thickness (`GRID_WIDTH`, default 1; `GridWidthPreference`: a slider 1-5 plus a field where up to `GridLines.MAX_WIDTH` = 20 can be typed), `GRID_STYLE`
  dotted (default) / dashed / solid, `GRID_COLOR_MODE` auto (default) / custom with `GRID_COLOR` (`#RRGGBB`, the Colors screen's swatch and picker) and a live
  preview. Auto = the theme's `colorOnSurface` (so it follows the custom Text colour) at alpha 0x30. The line is an `ItemDecoration` under each
  row, full width, dashes 6 x width on / 4 x width off, dots = zero-length dashes with round caps, 3 x width apart. Horizontal only (one column). Not tested on a device; the unused grid view is not covered.
- Search dialog (owner request 2026-12-22; `filelist/SearchDialogFragment.kt`, `SearchCriteria.kt`, `SearchFileListLiveData.kt`): the toolbar's search
  icon (and Ctrl+F) opens a dialog instead of the old `SearchView`: Include and Exclude fields (comma-separated: a word is part of the name, `.ext`
  the end of it, `*` and `?` wildcards, ignoring case; exclude also drops everything below a matching folder), "Recursive" (default on; off lists only the
  current folder), objects Any/Files/Folders, buttons Clear (keeps the dialog open) / Cancel / Search. Each field has a drop-down with the last 15
  entries (`Settings.SEARCH_INCLUDE_HISTORY`/`EXCLUDE_HISTORY`, one per line; the newest is put in the field when the dialog opens), and the
  recursive and objects choices are remembered. The providers are untouched: the filtering is done in `SearchFileListLiveData` (the provider is asked
  for the single include word, else for everything). While a search shows, the toolbar has a close (X) item (`action_close_search`), and back also ends it.
  `FileListViewModel.search(criteria)` / `stopSearching()` replace the old query string. Not tested on a device.
- `res/xml/shortcuts.xml` hardcodes `targetPackage="io.matriarch.files"`.
- Icon (owner, 2026-12-17): `art/matriarch_icon.png`, the owner's Dematerialis folder with a crown (gold `#DFC187`,
  14 px `#081218` border at 1024 px). Legacy, non-adaptive PNGs in `mipmap-*dpi` so the frame shows as drawn; no themed
  (monochrome) icon. TV banner `art/matriarch_banner.png`. The first, plum icon is kept in `art/backup/crown-folder/`.

## Build
- Arch Linux, Android SDK at `~/android/sdk` (`local.properties`), JDK 17
  (`JAVA_HOME=/usr/lib/jvm/java-17-openjdk`).
- `./gradlew assembleRelease` only (owner: no debug builds; the phone has the release-signed app, a debug build cannot
  update it).
- Release certificate SHA-256: `b54970c9...856d3` (check with `apksigner verify --print-certs`).
- Release key: `~/.android/matriarch-release.jks`, passwords in `~/.android/matriarch-release.properties`, copied to the
  gitignored `signing.properties`. Never commit either. Every release must use this key or installs can't update.

## Versions and releases
- `versionName` 0.0.N, `versionCode` 1000 + N (first: 0.0.1 = 1001), based on Material Files 1.7.5.
- After merging upstream: `app/AppUpgrader.kt` gates data migrations on upstream's version codes (up to 37 so far). A
  new upstream one (41, 42, ...) would never run here; give it the Matriarch versionCode of the release that ships it.
- Releases are normal GitHub releases, never pre-releases or drafts, so Obtainium finds them (owner). Tag `vX.Y.Z`,
  one asset `Matriarch-X.Y.Z.apk`, signed with the release key. Publish only when the owner asks.

## Device
- Do not install on a connected device without the owner's go-ahead.
