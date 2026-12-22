/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.hotkeys

import android.os.Bundle
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.HotkeysActivityBinding
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.showToast
import me.zhanghai.android.files.util.valueCompat

/** Settings > Keyboard shortcuts: a primary and a secondary keystroke for each command, or none. */
class HotkeysActivity : AppActivity() {
    private lateinit var binding: HotkeysActivityBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = HotkeysActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.hotkeys_title)

        binding.enabledSwitch.isChecked = Settings.HOTKEYS_ENABLED.valueCompat
        binding.enabledSwitch.setOnCheckedChangeListener { _, checked ->
            Settings.HOTKEYS_ENABLED.putValue(checked)
            updateEnabled()
        }
        Settings.HOTKEYS.observe(this) { rebuild() }
        updateEnabled()
    }

    private fun updateEnabled() {
        binding.list.alpha = if (binding.enabledSwitch.isChecked) 1f else 0.4f
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.hotkeys, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.action_reset_all -> {
                MaterialAlertDialogBuilder(this)
                    .setMessage(R.string.hotkeys_reset_all_message)
                    .setPositiveButton(android.R.string.ok) { _, _ -> Hotkeys.resetAll() }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }

    private fun describe(hotkey: Hotkey): String {
        val none = getString(R.string.hotkeys_none)
        return getString(
            R.string.hotkeys_summary_format,
            Hotkeys.get(hotkey, 0)?.label ?: none, Hotkeys.get(hotkey, 1)?.label ?: none
        )
    }

    // Shows what Android delivers for a key press: if nothing shows, the system keeps the key.
    private fun showKeyTester() {
        val text = TextView(this).apply {
            setPadding(64, 32, 64, 0)
            typeface = android.graphics.Typeface.MONOSPACE
            setText(R.string.hotkeys_test_prompt)
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.hotkeys_test_title)
            .setView(text)
            .setPositiveButton(R.string.close, null)
            .create()
        dialog.setOnKeyListener { _, keyCode, event ->
            val action = when (event.action) {
                KeyEvent.ACTION_DOWN -> "down"
                KeyEvent.ACTION_UP -> "up"
                else -> "other"
            }
            val keystroke = Keystroke.fromEvent(event)
            val hotkey = Hotkeys.find(event)
            text.text = buildString {
                appendLine("$action  ${KeyEvent.keyCodeToString(keyCode)} ($keyCode)")
                appendLine("shortcut: ${keystroke.label}")
                appendLine(
                    "ctrl=${event.isCtrlPressed} alt=${event.isAltPressed} " +
                        "shift=${event.isShiftPressed} meta=${event.isMetaPressed}"
                )
                appendLine("metaState=0x${Integer.toHexString(event.metaState)}")
                appendLine("device: ${event.device?.name} (id ${event.deviceId})")
                appendLine("repeat=${event.repeatCount} scanCode=${event.scanCode}")
                append("command: ${hotkey?.let { getString(it.titleRes) } ?: "none"}")
            }
            // Keep everything inside the tester, also Back.
            keyCode != KeyEvent.KEYCODE_BACK || event.action != KeyEvent.ACTION_UP
        }
        dialog.show()
    }

    private fun rebuild() {
        binding.list.removeAllViews()
        val tester = layoutInflater.inflate(R.layout.hotkey_item, binding.list, false)
        tester.findViewById<TextView>(R.id.titleText).setText(R.string.hotkeys_test_title)
        tester.findViewById<TextView>(R.id.summaryText).setText(R.string.hotkeys_test_summary)
        tester.setOnClickListener { showKeyTester() }
        binding.list.addView(tester)
        for (hotkey in Hotkey.entries) {
            val row = layoutInflater.inflate(R.layout.hotkey_item, binding.list, false)
            row.findViewById<TextView>(R.id.titleText).setText(hotkey.titleRes)
            row.findViewById<TextView>(R.id.summaryText).text = describe(hotkey)
            row.setOnClickListener { showSlotChooser(hotkey) }
            binding.list.addView(row)
        }
    }

    private fun showSlotChooser(hotkey: Hotkey) {
        val none = getString(R.string.hotkeys_none)
        val items = arrayOf(
            getString(R.string.hotkeys_primary_format, Hotkeys.get(hotkey, 0)?.label ?: none),
            getString(R.string.hotkeys_secondary_format, Hotkeys.get(hotkey, 1)?.label ?: none),
            getString(R.string.hotkeys_reset_command)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(hotkey.titleRes)
            .setItems(items) { _, which ->
                if (which == 2) {
                    Hotkeys.reset(hotkey)
                } else {
                    showCapture(hotkey, which)
                }
            }
            .show()
    }

    private fun showCapture(hotkey: Hotkey, slot: Int) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(hotkey.titleRes)
            .setMessage(
                getString(
                    if (slot == 0) R.string.hotkeys_capture_primary else R.string.hotkeys_capture_secondary
                )
            )
            .setNeutralButton(R.string.hotkeys_clear) { _, _ -> Hotkeys.set(hotkey, slot, null) }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.setOnKeyListener { d, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN || Keystroke.isModifier(keyCode)) {
                return@setOnKeyListener false
            }
            val keystroke = Keystroke.fromEvent(event)
            if (keyCode == KeyEvent.KEYCODE_BACK && !keystroke.ctrl && !keystroke.alt) {
                return@setOnKeyListener false
            }
            // A letter or digit on its own would fight with typing.
            if (event.unicodeChar != 0 && !keystroke.ctrl && !keystroke.alt && !keystroke.meta) {
                showToast(R.string.hotkeys_needs_modifier)
                return@setOnKeyListener true
            }
            val clash = Hotkeys.usedBy(keystroke, hotkey, slot)
            if (clash != null) {
                // The keystroke moves here from the other command.
                Hotkeys.set(clash.first, clash.second, null)
                showToast(getString(R.string.hotkeys_moved_format, clash.first.let { getString(it.titleRes) }))
            }
            Hotkeys.set(hotkey, slot, keystroke)
            d.dismiss()
            true
        }
        dialog.show()
    }
}
