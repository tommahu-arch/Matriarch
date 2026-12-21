#!/usr/bin/env bash
# Builds the libarchive JNI wrapper (https://github.com/zhanghai/libarchive-android, Apache-2.0) with the libarchive
# release named in LIBARCHIVE_VERSION instead of the one its latest published release bundles, so that security fixes
# are not held up by the wrapper's release schedule. Output: libarchive/libarchive.aar (git-ignored; run this before
# assembleRelease after a fresh checkout). The other bundled libraries (zlib, bzip2, xz, lz4, zstd, mbedtls) are the
# ones the wrapper's WRAPPER_REF pins.
#
#   libarchive/build.sh            # builds everything (all four ABIs)
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
tag="$(tr -d '[:space:]' < "$here/LIBARCHIVE_VERSION")"
ref="$(tr -d '[:space:]' < "$here/WRAPPER_REF")"
work="$here/build"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/android/sdk}"
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk}"
if [ ! -d "$work/.git" ]; then
    mkdir -p "$work"
    git clone -q https://github.com/zhanghai/libarchive-android "$work"
fi
cd "$work"
git fetch -q origin
git checkout -q "$ref"
git submodule update --init --depth 1 -q
(cd library/src/main/jni/external/libarchive && git fetch -q --depth 1 origin tag "$tag" && git checkout -q "$tag")
./gradlew :library:assembleRelease -q
cp library/build/outputs/aar/library-release.aar "$here/libarchive.aar"
echo "Built libarchive $tag with the wrapper at $ref: $here/libarchive.aar"
