/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.hotkeys

import android.view.KeyEvent
import androidx.annotation.StringRes
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.app.defaultSharedPreferences
import me.zhanghai.android.files.settings.Settings
import org.json.JSONArray
import org.json.JSONObject

/** The commands that keys can trigger, each with a default primary and secondary keystroke. */
enum class Hotkey(
    @StringRes val titleRes: Int,
    val defaultPrimary: Keystroke?,
    val defaultSecondary: Keystroke? = null
) {
    BACK(R.string.hotkey_back, Keystroke(KeyEvent.KEYCODE_DPAD_LEFT, alt = true)),
    FORWARD(R.string.hotkey_forward, Keystroke(KeyEvent.KEYCODE_DPAD_RIGHT, alt = true)),
    NAVIGATE_UP(R.string.hotkey_navigate_up, Keystroke(KeyEvent.KEYCODE_DPAD_UP, alt = true)),
    GO_TO_PATH(R.string.hotkey_go_to_path, Keystroke(KeyEvent.KEYCODE_L, ctrl = true)),
    NEW_TAB(R.string.hotkey_new_tab, Keystroke(KeyEvent.KEYCODE_T, ctrl = true)),
    CLOSE_TAB(
        R.string.hotkey_close_tab, Keystroke(KeyEvent.KEYCODE_F4, ctrl = true),
        Keystroke(KeyEvent.KEYCODE_W, ctrl = true)
    ),
    EXIT(R.string.hotkey_exit, Keystroke(KeyEvent.KEYCODE_F4, alt = true)),
    CANCEL(R.string.hotkey_cancel, Keystroke(KeyEvent.KEYCODE_ESCAPE)),
    SEARCH(R.string.hotkey_search, Keystroke(KeyEvent.KEYCODE_F, ctrl = true)),
    REFRESH(
        R.string.hotkey_refresh, Keystroke(KeyEvent.KEYCODE_F5),
        Keystroke(KeyEvent.KEYCODE_R, ctrl = true)
    ),
    SHOW_HIDDEN(R.string.hotkey_show_hidden, Keystroke(KeyEvent.KEYCODE_H, ctrl = true)),
    NEW_FOLDER(
        R.string.hotkey_new_folder, Keystroke(KeyEvent.KEYCODE_N, ctrl = true),
        Keystroke(KeyEvent.KEYCODE_N, ctrl = true, shift = true)
    ),
    UNDO(R.string.hotkey_undo, Keystroke(KeyEvent.KEYCODE_Z, ctrl = true)),
    REDO(
        R.string.hotkey_redo, Keystroke(KeyEvent.KEYCODE_Y, ctrl = true),
        Keystroke(KeyEvent.KEYCODE_Z, ctrl = true, shift = true)
    ),
    SELECT_ALL(R.string.hotkey_select_all, Keystroke(KeyEvent.KEYCODE_A, ctrl = true)),
    INVERT_SELECTION(R.string.hotkey_invert_selection, Keystroke(KeyEvent.KEYCODE_I, ctrl = true)),
    CUT(R.string.hotkey_cut, Keystroke(KeyEvent.KEYCODE_X, ctrl = true)),
    COPY(R.string.hotkey_copy, Keystroke(KeyEvent.KEYCODE_C, ctrl = true)),
    PASTE(R.string.hotkey_paste, Keystroke(KeyEvent.KEYCODE_V, ctrl = true)),
    RENAME(R.string.hotkey_rename, Keystroke(KeyEvent.KEYCODE_F2)),
    PROPERTIES(R.string.hotkey_properties, Keystroke(KeyEvent.KEYCODE_ENTER, alt = true)),
    DELETE(R.string.hotkey_delete, Keystroke(KeyEvent.KEYCODE_FORWARD_DEL)),
    DELETE_PERMANENT(
        R.string.hotkey_delete_permanent, Keystroke(KeyEvent.KEYCODE_FORWARD_DEL, shift = true)
    )
}

/**
 * The keystrokes in force: the defaults, overridden by what the person set in Settings > Keyboard
 * shortcuts (a JSON object from command name to `[primary, secondary]`, an empty string meaning none).
 */
object Hotkeys {
    private var cachedRaw: String? = null
    private var cachedMap: Map<Keystroke, Hotkey> = emptyMap()

    val enabled: Boolean
        get() = defaultSharedPreferences.getBoolean(
            application.getString(R.string.pref_key_hotkeys_enabled),
            application.resources.getBoolean(R.bool.pref_default_value_hotkeys_enabled)
        )

    private fun raw(): String =
        defaultSharedPreferences.getString(application.getString(R.string.pref_key_hotkeys), null)
            ?: application.getString(R.string.pref_default_value_hotkeys)

    private fun overrides(raw: String): JSONObject =
        try {
            JSONObject(raw)
        } catch (e: Exception) {
            JSONObject()
        }

    /** Slot 0 is the primary keystroke, slot 1 the secondary one. */
    fun get(hotkey: Hotkey, slot: Int): Keystroke? {
        val entry = overrides(raw()).optJSONArray(hotkey.name)
        if (entry == null || entry.length() <= slot) {
            return if (slot == 0) hotkey.defaultPrimary else hotkey.defaultSecondary
        }
        return Keystroke.parse(entry.optString(slot, ""))
    }

    fun isCustomised(hotkey: Hotkey): Boolean = overrides(raw()).has(hotkey.name)

    fun find(event: KeyEvent): Hotkey? {
        val raw = raw()
        synchronized(this) {
            if (raw != cachedRaw) {
                val map = mutableMapOf<Keystroke, Hotkey>()
                // Secondary keystrokes first, so that a primary one wins a clash.
                for (slot in intArrayOf(1, 0)) {
                    for (hotkey in Hotkey.entries) {
                        get(hotkey, slot)?.let { map[it] = hotkey }
                    }
                }
                cachedMap = map
                cachedRaw = raw
            }
            return cachedMap[Keystroke.fromEvent(event)]
        }
    }

    /** Which command, if any, other than [except], already uses [keystroke]. */
    fun usedBy(keystroke: Keystroke, except: Hotkey, exceptSlot: Int): Pair<Hotkey, Int>? {
        for (hotkey in Hotkey.entries) {
            for (slot in 0..1) {
                if (hotkey == except && slot == exceptSlot) {
                    continue
                }
                if (get(hotkey, slot) == keystroke) {
                    return hotkey to slot
                }
            }
        }
        return null
    }

    fun set(hotkey: Hotkey, slot: Int, keystroke: Keystroke?) {
        val all = overrides(raw())
        val array = JSONArray()
        for (i in 0..1) {
            array.put((if (i == slot) keystroke else get(hotkey, i))?.spec ?: "")
        }
        all.put(hotkey.name, array)
        Settings.HOTKEYS.putValue(all.toString())
    }

    fun reset(hotkey: Hotkey) {
        val all = overrides(raw())
        all.remove(hotkey.name)
        Settings.HOTKEYS.putValue(all.toString())
    }

    fun resetAll() {
        Settings.HOTKEYS.putValue(application.getString(R.string.pref_default_value_hotkeys))
    }
}
