#!/usr/bin/env bash
# Copyright (c) 2026 tommahu and Claude
#
# Builds lib7zip.so and libsevenzipjni.so for this computer (Linux x86_64, host JDK) into sevenzip/build/host/, so
# that the unit tests of the 7-Zip bridge can run without a device:
#   sevenzip/build-host.sh && MATRIARCH_SEVENZIP_DIR=$PWD/sevenzip/build/host ./gradlew :app:testDebugUnitTest
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
version="$(cat "$root/sevenzip/SEVENZIP_VERSION")"
src="$root/sevenzip/build/7zip-src"
if [ ! -d "$src" ] || [ "$(git -C "$src" describe --tags 2>/dev/null)" != "$version" ]; then
    rm -rf "$src"
    mkdir -p "$root/sevenzip/build"
    git clone --quiet --depth 1 --branch "$version" https://github.com/ip7z/7zip.git "$src"
fi
java_home="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk}"
out="$root/sevenzip/build/host"
obj="$root/sevenzip/build/obj-host"
mkdir -p "$out"
rm -rf "$obj"

(cd "$src/CPP/7zip/Bundles/Format7zF" && make -f makefile.gcc -j"$(nproc)" CC=clang CXX=clang++ USE_CLANG=1 DISABLE_RAR=1 O="$obj" \
    LFLAGS_NOEXECSTACK="-z noexecstack -Wl,-soname,lib7zip.so" >"$obj.log" 2>&1) \
    || { tail -30 "$obj.log"; exit 1; }
cp "$obj/7z.so" "$out/lib7zip.so"
clang++ -std=gnu++17 -O1 -g -fPIC -shared -fvisibility=hidden -D_REENTRANT -D_FILE_OFFSET_BITS=64 -Wall \
    -Wno-unused-parameter -I"$src/CPP" -I"$src/C" -I"$java_home/include" -I"$java_home/include/linux" \
    "$root/sevenzip/wrapper/sevenzip_jni.cpp" "$src/CPP/Common/MyWindows.cpp" \
    -L"$out" -l7zip -Wl,-rpath,'$ORIGIN' -o "$out/libsevenzipjni.so"
ls -l "$out"
