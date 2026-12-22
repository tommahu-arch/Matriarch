/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.hotkeys

import android.view.KeyEvent

/** A key with modifiers, written like `ctrl+shift+T` or `alt+DPAD_LEFT`. */
data class Keystroke(
    val keyCode: Int,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val shift: Boolean = false,
    val meta: Boolean = false
) {
    val spec: String
        get() = buildString {
            if (ctrl) append("ctrl+")
            if (alt) append("alt+")
            if (shift) append("shift+")
            if (meta) append("meta+")
            append(KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_"))
        }

    /** What the person sees, for example `Ctrl+Shift+T`. */
    val label: String
        get() = buildString {
            if (ctrl) append("Ctrl+")
            if (alt) append("Alt+")
            if (shift) append("Shift+")
            if (meta) append("Meta+")
            append(keyName(keyCode))
        }

    companion object {
        fun parse(spec: String): Keystroke? {
            var ctrl = false
            var alt = false
            var shift = false
            var meta = false
            var key: String? = null
            for (part in spec.split('+')) {
                when (part.lowercase()) {
                    "ctrl" -> ctrl = true
                    "alt" -> alt = true
                    "shift" -> shift = true
                    "meta" -> meta = true
                    else -> key = part
                }
            }
            val keyCode = KeyEvent.keyCodeFromString("KEYCODE_" + (key ?: return null))
            if (keyCode == KeyEvent.KEYCODE_UNKNOWN) {
                return null
            }
            return Keystroke(keyCode, ctrl, alt, shift, meta)
        }

        fun fromEvent(event: KeyEvent): Keystroke =
            Keystroke(event.keyCode, event.isCtrlPressed, event.isAltPressed, event.isShiftPressed, event.isMetaPressed)

        fun isModifier(keyCode: Int): Boolean =
            when (keyCode) {
                KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT,
                KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT,
                KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
                KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT,
                KeyEvent.KEYCODE_CAPS_LOCK, KeyEvent.KEYCODE_NUM_LOCK,
                KeyEvent.KEYCODE_SCROLL_LOCK, KeyEvent.KEYCODE_FUNCTION -> true
                else -> false
            }

        private fun keyName(keyCode: Int): String =
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> "Left"
                KeyEvent.KEYCODE_DPAD_RIGHT -> "Right"
                KeyEvent.KEYCODE_DPAD_UP -> "Up"
                KeyEvent.KEYCODE_DPAD_DOWN -> "Down"
                KeyEvent.KEYCODE_DEL -> "Backspace"
                KeyEvent.KEYCODE_FORWARD_DEL -> "Delete"
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "Enter"
                KeyEvent.KEYCODE_PAGE_UP -> "Page Up"
                KeyEvent.KEYCODE_PAGE_DOWN -> "Page Down"
                else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
                    .replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
                    .let { if (it.length == 1) it.uppercase() else it }
            }
    }
}
