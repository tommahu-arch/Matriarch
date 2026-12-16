#!/bin/bash
set -e

for shortcut in directory downloads file ftp_server; do
    inkscape -o "${shortcut}_shortcut_icon-mdpi.png" --export-area=15:15:93:93 -w 48 -h 48 "${shortcut}_shortcut_icon.svg"
    inkscape -o "${shortcut}_shortcut_icon-hdpi.png" --export-area=15:15:93:93 -w 72 -h 72 "${shortcut}_shortcut_icon.svg"
    inkscape -o "${shortcut}_shortcut_icon-xhdpi.png" --export-area=15:15:93:93 -w 96 -h 96 "${shortcut}_shortcut_icon.svg"
    inkscape -o "${shortcut}_shortcut_icon-xxhdpi.png" --export-area=15:15:93:93 -w 144 -h 144 "${shortcut}_shortcut_icon.svg"
    inkscape -o "${shortcut}_shortcut_icon-xxxhdpi.png" --export-area=15:15:93:93 -w 192 -h 192 "${shortcut}_shortcut_icon.svg"
done

