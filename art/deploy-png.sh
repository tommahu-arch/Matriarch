#!/bin/bash
set -e

for shortcut in directory downloads file ftp_server; do
    for dpi in {m,h,xh,xxh,xxxh}dpi; do
        cp "${shortcut}_shortcut_icon-${dpi}.png" "../app/src/main/res/mipmap-${dpi}/${shortcut}_shortcut_icon.png"
    done
done

