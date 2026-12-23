# Matriarch

A personal fork of [Material Files](https://github.com/zhanghai/MaterialFiles) by Hai Zhang, an open
source Material Design file manager for Android.

## Changes from Material Files

Modified since December 2026:

- Its own application ID (`io.matriarch.files`), name and icon, so it installs beside Material Files.
- Firebase Analytics and Crashlytics removed.
- Grid lines between the rows of the file list: thickness by slider or typed value, dashed, dotted or solid, automatic or custom colour, with a preview (Settings > Interface > Grid lines).
- Keyboard shortcuts with a primary and a secondary key per command (back/forward through folder history, parent folder, new tab, search, refresh, rename, properties, delete to trash or permanently, cut/copy/paste, undo and redo of rename, move and delete-to-trash, and more), editable or switched off in Settings > Keyboard shortcuts; Ctrl+click and Shift+click select. "Open in terminal" uses Termux; "Go up" is gone from the menu.
- Archives through 7-Zip 26.06 as a native library (LGPL; built without its unRAR-restricted code, so no RAR support from it): encrypted 7z (also with hidden file names), WIM/ESD/SWM, SquashFS, CramFS, ARJ, CHM, XAR, DMG, multi-volume `.7z.001`. The Create archive dialog offers zip, 7z, tar.gz/bz2/xz/zst with compression level, method, solid mode, password with AES-256/AES-128/ZipCrypto, file name encryption (7z), split volumes and a check after creating. libarchive still handles tar, RAR and the rest. Also split zip (`.z01`, `.zip.001`), ISO/CAB/MSI/VHD and NSIS installers through 7-Zip, and Brotli `.br` files.
- Rclone remotes in Add storage: rclone runs as a library and serves the remote as WebDAV on localhost, which the
  built-in WebDAV client reads (set up remotes with the in-app wizard, edit or import an `rclone.conf`; duplicate,
  edit and delete remotes from the Add storage list; arm64 only). Rclone is MIT licensed.
- Material 3 is the only style, with an accent colour you choose (default `#6BA57E`) or the system colours. The
  accent colour needs Android 12; older versions get the default Material 3 colours.
- The Screenshots bookmark finds the folder the device really uses (Samsung: `DCIM/Screenshots`).
- The drawer shows the root directory only when root or Shizuku is available.
- New drawer icons for the root directory, internal storage and screenshots.
- Checksums: big files are no longer hashed automatically (limit in settings, default 128 MB) and each algorithm can
  be calculated on its own; a save button writes a `.sha256`-style file next to the file; "Generate checksum" in the
  selection menu covers files and folders; tapping a checksum file lists its entries and a Verify button checks them on demand (all of them, or each file on its own, with a button
  to copy each hash). Also CRC32C, Adler-32, XXH64, SHA-224/384, SHA3-256/512, BLAKE2b and BLAKE3; Settings > Checksum algorithms
  chooses which ones are shown and offered for generating (verifying always knows all of them).
- An Exit item in the drawer, and a confirmation when the back gesture would close the app.
- The notification of a copy, move or archive job shows the current and the average transfer speed.
- Secondary text (dates and the like) is faded a quarter of the way from the text colour to the background, in the light and the dark theme.
- The date format dialog previews the current date and time as you type.
- Settings > Colors: the theme color, and replacements for the background, panels, highlight, primary, text, secondary text and folder colours generated from it, separately for the dark and the light theme.
- Font (system families) and text size settings: an overall size (80–150%) plus separate sizes (60–130%) for file names, the date and size line, and the drawer captions, on a "Text sizes" screen.
- Credentials: saved servers are encrypted with an Android Keystore key and kept out of backups; optional fingerprint
  requirement for saved credentials; SFTP can ask for the key's passphrase each time; SFTP host keys are checked (trust on
  first use, warning when a key changes).
- "Software dependencies" in the drawer: every library compiled in, with the built-in and the newest version online, and a
  status (up to date, update, held back, vulnerable, obsolete); the drawer icon turns into a warning when something needs
  action. The lookup (Maven repositories, osv.dev) can be switched off in the settings.
- Abandoned libraries replaced by own or current code (Insetter, slf4j-android, speed-dial, advrecyclerview, simplemenu-preference, preferencex and others); settings screens now use plain `androidx.preference`. Transitive libraries are raised to their newest stable versions through Gradle constraints; finished libraries show as "Final release" instead of "Obsolete".
- Own folder icon (the front panel takes the accent colour).
- "File servers" in the drawer: the FTP server and a new SFTP server (SSH), each with its own setup page. SFTP logs in with a password, authorized public keys or both and shows its host key fingerprints.
- Icons in the per-item menu, with a "Checksum" entry below "Compress".
- Date format for the file list is a pattern you type (default `dd-MMM-yy HH:mm:ss`, shown as `17-DEC-26 14:05:33`); folders show their date too.
- The [+] button opens one dialog (name, folder or file) instead of a speed dial. Settings > Add button changes its shape (circle, rounded, soft or cut corners), its size, its colour (default: the highlight colour) and its position (drag it on a preview screen; reset available).
- The navigation drawer panel has the same tint in portrait and landscape.
- Search results show the folder they are in, and their menu has "Open parent folder".
- The About screen links to this fork, credits Hai Zhang as the original author of Material Files (with a link to it)
  and says that Matriarch is not affiliated with or endorsed by them.
- The standard folders and the bookmarks are one list, "Bookmarks". The standard folders are offered as ready-made
  bookmarks and can be edited or removed. Each bookmark can have an icon: a built-in one, one from an installed icon
  pack (ADW/Nova/Apex/GO), or a PNG or SVG file.
  The path of a bookmark can be typed or pasted as well as browsed, and separators (lines in the drawer) can be added
  between bookmarks and reordered like them.
- Tabs above the path bar, each with its own history and named after its folder; [+] opens another one, tapping the
  current tab or long-pressing any tab closes it.
- Split view (a button in the drawer): two file lists side by side in landscape and one above the other in portrait,
  with a divider that has a handle you can drag; pressing and holding it offers closing the split view, swapping the panes and
  equal sizes. The drawer acts on the pane you touched last.
- Phone layout: the toolbar stays in place when scrolling, file rows are 56 dp and the tab row, path bar and toolbar are
  lower, so more files fit on the screen.
- Custom colors come set to the owner's dark theme (background `#081218`, panels and top bar `#242C25`, highlight and
  primary `#6BA57E`, text `#FFFFFF`, secondary text `#ADAFAA`); the light theme is generated. "Auto" or "Reset all
  colors" restores the generated colours or these defaults respectively.
- A "Top bar" custom colour for the toolbar, tabs and path bar, the same whether the list is scrolled or not.
- The About screen credits tommahu and Claude as the makers of Matriarch and Arcticons for the icons.
- The file and folder icons in the list are outline icons from [Arcticons](https://github.com/Arcticons-Team/Arcticons)
  (CC BY-SA 4.0), converted to vector drawables (`res/drawable/file_*_icon.xml`, the source icon is named in each file).
- Five more file type icons: disk image (`.iso`, `.img`, `.dmg`), configuration or data (`.json`, `.xml`, `.yaml`,
  `.toml`), database (`.db`, `.sqlite`), torrent and subtitles (`.srt`, `.vtt`, `.ass`). Disk images moved out of the
  archive icon and JSON/XML/YAML out of the code icon.
- Settings > File associations: rules per file extension with an icon (a built-in file type icon, an icon from an
  installed icon pack, or a PNG/SVG file), an optional type to treat the files as, and a default app ("Ask" leaves it
  to Android). A read-only list shows what Matriarch already knows, grouped by icon.
- The sort button offers eight sort orders with icons, as MiXplorer does (filenames A > Z / Z > A, smallest / largest, oldest / latest,
  extensions A > Z / Z > A), then "Keep folders first", "Show hidden files" and where a sort goes: "Only for this tab" (the
  default: temporary, other tabs and folders are untouched), "Only for this folder" (saved as that folder's own sort) or
  "Default for all folders". The sort icon in the bar shows the current rule, and Settings > Behavior > "File and folders sort
  rules" resets them all. The list/grid view buttons are gone: the file list is a list only for now.
- Search is a dialog: include and exclude lists (words, `.ext`, wildcards) with a history of earlier entries, recursive or
  this folder only, files, folders or both; a close button ends the search.
- Select all is a button in the top bar; with one item selected the bar also has rename (an "Ab" and cursor icon) before cut.
- Settings: a Dark mode choice (Light / Dark / Follow system...) above Colors, a Font screen with a preview (each font drawn in
  itself), a Usage ring screen with a preview, sliders and color pickers, a Long filename display screen with a preview, and a
  "Drawer customizations" section (Storage, Bookmarks, Usage ring). "Black night mode" (set the dark Background color to
  #000000 instead), "File list animation" and the drawer swipe hint were removed.
- The path bar's long-press menu offers copy path, open in new tab, open in new split view tab, set as startup folder and add to bookmarks, with icons.
- A trash: deleting moves files to a hidden `.matriarch-trash` folder on the same storage, with a Trash screen
  in the drawer to restore or delete for good, and a "Permanent deletion" checkbox in the delete dialog. Items older
  than 45 days (setting) are removed. Remote storage and archives are still deleted for good.
- In selection mode the number of selected files is circled; tapping it offers select all, select none, invert
  selection and select by extension.
- pCloud as a native storage (Add storage > pCloud): sign in on pCloud's own page, browse, download, upload,
  rename, copy and move on the server, with previews made by pCloud's servers.
- The drawer shows free space for pCloud, WebDAV, rclone (Google Drive and others), SFTP and SMB storages. - Optional usage ring after each storage in the drawer (Settings): the space used, in the text colour until a warning
  threshold (75 %, gold) and a critical one (85 %, red), both editable. Matriarch's SFTP server reports free space.
- Drawer rows: swipe a storage, SD card or bookmark right for remove, change name and icon, and settings; a long press drags
  it to a new place.
- Saved passwords, keys and tokens are encrypted under a master key that your fingerprint (or screen lock) releases
  once each time the app starts; before that, nothing can read them. The rclone configuration is stored encrypted too.
- Copies to pCloud show two phases in the notification (caching, then copying) with the real upload speed; the temporary
  files are wiped and swept at start, as are the `.part` files of interrupted local copies. Every pCloud upload is checked
  against pCloud's own SHA-1, and an upload interrupted while sending is offered again (whole) at the next start.
- File jobs can be paused and resumed from their notification; Exit removes the notifications.

See [ROADMAP.md](ROADMAP.md) for what is planned.

## Installing

Get the APK from [Releases](https://github.com/tommahu-arch/Matriarch/releases), or add
`https://github.com/tommahu-arch/Matriarch` to [Obtainium](https://github.com/ImranR98/Obtainium) to get updates.

## Building

    ./gradlew assembleRelease   # needs signing.properties, see signing.properties.example

## License

    Copyright (C) 2018 Hai Zhang
    Copyright (C) 2026 tommahu and Claude (Matriarch changes)

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
