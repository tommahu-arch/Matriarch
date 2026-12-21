#!/usr/bin/env bash
# Copyright (c) 2026 tommahu and Claude
#
# Builds lib7zip.so (7-Zip's format library, the Linux "7z.so" bundle of CPP/7zip/Bundles/Format7zF) for the
# app's ABIs into app/src/main/jniLibs/. The result is not committed.
#
#   [ABIS="arm64-v8a armeabi-v7a x86 x86_64"] sevenzip/build.sh [version]    version defaults to sevenzip/SEVENZIP_VERSION
#
# The RAR code (files under the "unRAR license restriction") is left out with DISABLE_RAR=1: nothing built here
# contains it. The rest is LGPL 2.1+, BSD or public domain (see DOC/License.txt in the source). The source is
# cloned to sevenzip/build/ (ignored by git). Needs git, make and the Android NDK (ANDROID_HOME or ~/android/sdk).
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
version="${1:-$(cat "$root/sevenzip/SEVENZIP_VERSION")}"
sdk="${ANDROID_HOME:-$HOME/android/sdk}"
ndk="$(ls -d "$sdk"/ndk/* | sort -V | tail -1)"
toolchain="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
api=24
abis="${ABIS:-arm64-v8a}"

src="$root/sevenzip/build/7zip-src"
if [ ! -d "$src" ] || [ "$(git -C "$src" describe --tags 2>/dev/null)" != "$version" ]; then
    rm -rf "$src"
    mkdir -p "$root/sevenzip/build"
    git clone --quiet --depth 1 --branch "$version" https://github.com/ip7z/7zip.git "$src"
fi
echo "$version" > "$root/sevenzip/build/BUILT_VERSION"

# The unRAR-restricted sources must not be part of the build, whatever the makefile does.
if ls "$src"/CPP/7zip/Compress/Rar* >/dev/null 2>&1; then
    echo "(RAR sources are present in the tree but excluded by DISABLE_RAR=1)"
fi

for abi in $abis; do
    case "$abi" in
        arm64-v8a)   triple=aarch64-linux-android ;;
        armeabi-v7a) triple=armv7a-linux-androideabi ;;
        x86)         triple=i686-linux-android ;;
        x86_64)      triple=x86_64-linux-android ;;
        *) echo "unknown ABI $abi" >&2; exit 1 ;;
    esac
    out="$root/app/src/main/jniLibs/$abi"
    obj="$root/sevenzip/build/obj-$abi"
    mkdir -p "$out"
    rm -rf "$obj"
    echo "== $abi"
    # LIB2: Android has no libpthread. LFLAGS_NOEXECSTACK is only added to the link line: 16 KB pages and a static
    # libc++ keep the library self-contained.
    (cd "$src/CPP/7zip/Bundles/Format7zF" && make -f makefile.gcc -j"$(nproc)" \
        CC="$toolchain/$triple$api-clang" CXX="$toolchain/$triple$api-clang++" \
        DISABLE_RAR=1 USE_CLANG=1 O="$obj" LIB2=-ldl \
        LFLAGS_NOEXECSTACK="-z noexecstack -Wl,-z,max-page-size=16384 -static-libstdc++ -Wl,-soname,lib7zip.so" >"$obj.log" 2>&1) \
        || { tail -30 "$obj.log"; echo "build failed for $abi" >&2; exit 1; }
    cp "$obj/7z.so" "$out/lib7zip.so"
    ls -l "$out/lib7zip.so"
    # The JNI bridge (libsevenzipjni.so) links against lib7zip.so and carries the few 7-Zip sources it needs.
    "$toolchain/$triple$api-clang++" -std=gnu++17 -O2 -fPIC -shared -fvisibility=hidden -DNDEBUG -D_REENTRANT \
        -D_FILE_OFFSET_BITS=64 -Wall -Wno-unused-parameter -I"$src/CPP" -I"$src/C" \
        "$root/sevenzip/wrapper/sevenzip_jni.cpp" "$src/CPP/Common/MyWindows.cpp" \
        -L"$out" -l7zip -static-libstdc++ -Wl,-z,max-page-size=16384 -Wl,-z,noexecstack -Wl,--exclude-libs,ALL -Wl,-s \
        -o "$out/libsevenzipjni.so" 2>"$obj-jni.log" \
        || { cat "$obj-jni.log" | head -60; echo "JNI bridge failed for $abi" >&2; exit 1; }
    ls -l "$out/libsevenzipjni.so"
done
echo "Built 7-Zip $version for: $abis"
