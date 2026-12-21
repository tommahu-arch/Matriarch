#!/usr/bin/env bash
# Copyright (c) 2026 tommahu and Claude
#
# Builds librclone.so (rclone as a library, with the trimmed backend list and JNI entry points of
# rclone/wrapper) for the app's ABIs into app/src/main/jniLibs/. The result is not committed.
#
#   [ABIS="arm64-v8a ..."] rclone/build.sh [version]     version defaults to the one in rclone/RCLONE_VERSION, e.g. v1.76.1
#
# Needs Go (GO=/path/to/go to override), git and the Android NDK (ANDROID_HOME or ~/android/sdk).
# The rclone source is cloned to rclone/build/ (ignored by git). Go's module checksums (go.sum of
# rclone's tag) make the build reproducible for a given version and Go release.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
version="${1:-$(cat "$root/rclone/RCLONE_VERSION")}"
go_bin="${GO:-go}"
sdk="${ANDROID_HOME:-$HOME/android/sdk}"
ndk="$(ls -d "$sdk"/ndk/* | sort -V | tail -1)"
toolchain="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
api=24

src="$root/rclone/build/rclone-src"
if [ ! -d "$src" ] || [ "$(git -C "$src" describe --tags 2>/dev/null)" != "$version" ]; then
    rm -rf "$src"
    mkdir -p "$root/rclone/build"
    git clone --quiet --depth 1 --branch "$version" https://github.com/rclone/rclone.git "$src"
fi
rm -rf "$src/matriarch"
cp -r "$root/rclone/wrapper" "$src/matriarch"
echo "$version" > "$root/rclone/build/BUILT_VERSION"

build() { # abi goarch cc [goarm]
    local abi="$1" goarch="$2" cc="$3" goarm="${4:-}"
    local out="$root/app/src/main/jniLibs/$abi"
    mkdir -p "$out"
    echo "== $abi"
    (cd "$src" && CGO_ENABLED=1 GOOS=android GOARCH="$goarch" GOARM="$goarm" \
        CC="$toolchain/$cc" "$go_bin" build -buildmode=c-shared -trimpath \
        -tags noselfupdate -ldflags "-s -w -extldflags=-Wl,-z,max-page-size=16384" \
        -o "$out/librclone.so" ./matriarch)
    rm -f "$out/librclone.h"
}

# Each ABI adds about 20 MB to the APK, so only arm64 is built by default (every phone and tablet
# of the last years). ABIS="arm64-v8a armeabi-v7a x86_64 x86" builds more; the app reports that
# rclone is missing on an ABI without the library.
for abi in ${ABIS:-arm64-v8a}; do
    case "$abi" in
        arm64-v8a) build "$abi" arm64 aarch64-linux-android$api-clang ;;
        armeabi-v7a) build "$abi" arm armv7a-linux-androideabi$api-clang 7 ;;
        x86_64) build "$abi" amd64 x86_64-linux-android$api-clang ;;
        x86) build "$abi" 386 i686-linux-android$api-clang ;;
        *) echo "unknown ABI $abi" >&2; exit 1 ;;
    esac
done
ls -la "$root"/app/src/main/jniLibs/*/librclone.so
