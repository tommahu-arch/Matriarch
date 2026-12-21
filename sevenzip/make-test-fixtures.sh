#!/usr/bin/env bash
# Copyright (c) 2026 tommahu and Claude
#
# Makes the small archives of app/src/test/resources/sevenzip with the desktop 7-Zip (7z or 7zz in PATH). They are
# committed; run this only to change them. All hold the same tree (see SevenZipNativeTest): "hello.txt", "dir/numbers.txt"
# (a few KB of text), "dir/empty.txt" and "dir/ünï.txt" (non-ASCII name). The password is "secret".
set -euo pipefail
z7="$(command -v 7zz || command -v 7z)"
out="$(cd "$(dirname "$0")/.." && pwd)/app/src/test/resources/sevenzip"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p "$out" "$work/tree/dir"
printf 'Hello, 7-Zip!\n' > "$work/tree/hello.txt"
seq 1 3000 > "$work/tree/dir/numbers.txt"
: > "$work/tree/dir/empty.txt"
printf 'unicode name\n' > "$work/tree/dir/ünï.txt"
# A larger, hard to compress file so that the multi-volume archive really has several volumes.
head -c 40000 /dev/urandom > "$work/tree/dir/random.bin"
rm -f "$out"/*
cd "$work/tree"
"$z7" a -t7z -bso0 -bsp0 "$out/plain.7z" . > /dev/null
"$z7" a -t7z -bso0 -bsp0 -psecret "$out/encrypted.7z" . > /dev/null
"$z7" a -t7z -bso0 -bsp0 -psecret -mhe=on "$out/header-encrypted.7z" . > /dev/null
"$z7" a -t7z -bso0 -bsp0 -v16k -mx=0 "$out/multi.7z" . > /dev/null
"$z7" a -twim -bso0 -bsp0 "$out/image.wim" . > /dev/null
cp dir/random.bin "$out/random.bin.expected"
ls -l "$out"
