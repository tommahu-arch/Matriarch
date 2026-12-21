# 7-Zip in Matriarch

7-Zip's format library built as a shared library, with a small JNI bridge. Added 2026-12-21.

- `build.sh [version]` builds `lib7zip.so` (the official `Bundles/Format7zF` makefile, `DISABLE_RAR=1`) and
  `libsevenzipjni.so` (`wrapper/sevenzip_jni.cpp`) for `ABIS` (default arm64-v8a) into `app/src/main/jniLibs/`.
  The version is in `SEVENZIP_VERSION`; the source is cloned to `build/` (ignored by git).
- `build-host.sh` builds the same for this computer into `build/host/`, for the unit tests
  (`SevenZipNativeTest`, skipped when the host libraries are missing). `make-test-fixtures.sh` makes the archives in
  `app/src/test/resources/sevenzip` with the desktop 7-Zip.
- Licence: 7-Zip is LGPL 2.1+ (parts BSD 3-clause or public domain). The files under the "unRAR license restriction"
  (`Rar*`, `RarAes`, `Rar5Aes`, ...) are not compiled: RAR stays with libarchive. Matriarch is GPL-3.0, which can
  include LGPL code.
- Kotlin side: `provider/archive/sevenzip/SevenZipNative.kt` (`SevenZipNative` object, the callback interfaces).
