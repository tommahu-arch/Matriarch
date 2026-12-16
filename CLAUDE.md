# Matriarch

Personal fork of the Android file manager Material Files (https://github.com/zhanghai/MaterialFiles,
GPL-3.0).
Fork: https://github.com/tommahu-arch/Matriarch (`origin`, branch `main`); upstream is `zhanghai/MaterialFiles`
(`upstream`, branch `master`). Push only when the owner asks. Merge upstream with
`git fetch upstream && git merge upstream/master`.

## Licence rules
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
  default `#6BA57E`, or "system". `CustomThemeHelper` reapplies black night mode over the generated palette.
- `res/xml/shortcuts.xml` hardcodes `targetPackage="io.matriarch.files"`.
- Icon (owner, 2026-12-17): `art/matriarch_icon.png`, the owner's Dematerialis folder with a crown (gold `#DFC187`,
  14 px `#081218` border at 1024 px). Legacy, non-adaptive PNGs in `mipmap-*dpi` so the frame shows as drawn; no themed
  (monochrome) icon. TV banner `art/matriarch_banner.png`. The first, plum icon is kept in `art/backup/crown-folder/`.

## Build
- Arch Linux, Android SDK at `~/android/sdk` (`local.properties`), JDK 17
  (`JAVA_HOME=/usr/lib/jvm/java-17-openjdk`).
- `./gradlew assembleDebug`, `./gradlew assembleRelease`.
- Release certificate SHA-256: `b54970c9...856d3` (check with `apksigner verify --print-certs`).
- Release key: `~/.android/matriarch-release.jks`, passwords in `~/.android/matriarch-release.properties`, copied to the
  gitignored `signing.properties`. Never commit either. Every release must use this key or installs can't update.

## Device
- Do not install on a connected device without the owner's go-ahead.
