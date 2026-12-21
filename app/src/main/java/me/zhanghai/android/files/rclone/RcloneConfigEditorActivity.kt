/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.EditText
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.Toolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.util.layoutInflater
import org.json.JSONObject
import java.io.IOException

/**
 * Edits the rclone config as text. Saving checks that every remote has a name and a type, then
 * stops the running servers so that the changes are used by the next request.
 */
class RcloneConfigEditorActivity : AppActivity() {
    private lateinit var configEdit: EditText

    private var savedText = ""

    private val hasChanges: Boolean
        get() = configEdit.text.toString() != savedText

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(), this::onImportResult
    )

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"), this::onExportResult
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Passwords and tokens are on this screen: no screenshots, and a blank preview in the recent apps.
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE
        )
        setContentView(R.layout.rclone_config_editor_activity)
        setSupportActionBar(findViewById<Toolbar>(R.id.toolbar))
        setTitle(R.string.rclone_editor_title)
        supportActionBar?.subtitle = getString(
            if (RcloneConfig.isStoredEncrypted()) R.string.rclone_editor_stored_encrypted
            else R.string.rclone_editor_stored_plain
        )
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        configEdit = findViewById(R.id.configEdit)
        savedText = RcloneConfig.readText()
        if (savedInstanceState == null) {
            configEdit.setText(savedText)
            intent.getStringExtra(EXTRA_REMOTE)?.let { showRemote(it) }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                confirmLeave()
            }
        })
    }

    /** Puts the cursor on the header of the remote and scrolls it into view. */
    private fun showRemote(name: String) {
        val index = savedText.indexOf("[$name]")
        if (index < 0) {
            return
        }
        configEdit.setSelection(index)
        configEdit.post {
            val layout = configEdit.layout ?: return@post
            val top = layout.getLineTop(layout.getLineForOffset(index))
            findViewById<androidx.core.widget.NestedScrollView>(R.id.scrollView)
                .scrollTo(0, top)
        }
    }

    companion object {
        const val EXTRA_REMOTE = "me.zhanghai.android.files.rclone.extra.REMOTE"
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.rclone_config_editor, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            android.R.id.home -> {
                confirmLeave()
                true
            }
            R.id.action_save -> {
                save()
                true
            }
            R.id.action_add_remote -> {
                chooseProvider()
                true
            }
            R.id.action_import -> {
                importLauncher.launch(arrayOf("*/*"))
                true
            }
            R.id.action_export -> {
                exportLauncher.launch("rclone.conf")
                true
            }
            else -> super.onOptionsItemSelected(item)
        }

    private fun confirmLeave() {
        if (!hasChanges) {
            finish()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.rclone_editor_discard_title)
            .setPositiveButton(R.string.rclone_editor_discard) { _, _ -> finish() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun save() {
        val text = configEdit.text.toString()
        try {
            RcloneConfig.writeText(text)
        } catch (e: IOException) {
            Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
            return
        }
        savedText = text
        // The servers hold the old configuration; they start again with the next request.
        Thread { RcloneServers.stopAll() }.start()
        Toast.makeText(this, R.string.rclone_editor_saved, Toast.LENGTH_SHORT).show()
    }

    /** Lists the backends built into the library, then asks for a name and adds a stub. */
    private fun chooseProvider() {
        Thread {
            val providers = try {
                val array = Rclone.call("config/providers").getJSONArray("providers")
                (0 until array.length()).map { array.getJSONObject(it) }
                    .sortedBy { it.getString("Description").lowercase() }
            } catch (e: IOException) {
                runOnUiThread { Toast.makeText(this, e.message, Toast.LENGTH_LONG).show() }
                return@Thread
            }
            runOnUiThread { showProviders(providers) }
        }.start()
    }

    private fun showProviders(providers: List<JSONObject>) {
        if (isFinishing) {
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.rclone_editor_add_remote)
            .setItems(
                providers.map {
                    // Some descriptions list dozens of services.
                    val description = it.getString("Description")
                    val short = if (description.length > 60) description.take(57) + "…" else description
                    "$short (${it.getString("Name")})"
                }
                    .toTypedArray()
            ) { _, which -> askName(providers[which]) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun askName(provider: JSONObject) {
        val type = provider.getString("Name")
        val edit = EditText(this).apply {
            setSingleLine()
            setText(uniqueName(type))
            setSelection(text.length)
        }
        val padding = (24 * resources.displayMetrics.density).toInt()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.rclone_editor_remote_name)
            .setView(android.widget.FrameLayout(this).apply {
                setPadding(padding, padding / 2, padding, 0)
                addView(edit)
            })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = edit.text.toString().trim()
                    // These would end the section header.
                    .replace(Regex("[\\[\\]\\s:]"), "")
                if (name.isEmpty()) {
                    return@setPositiveButton
                }
                if (hasRemote(name)) {
                    Toast.makeText(
                        this, getString(R.string.rclone_editor_remote_name_taken_format, name),
                        Toast.LENGTH_LONG
                    ).show()
                    return@setPositiveButton
                }
                insertStub(name, provider)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun hasRemote(name: String): Boolean =
        configEdit.text.lines().any { it.trim() == "[$name]" }

    private fun uniqueName(base: String): String {
        var name = base
        var number = 1
        while (hasRemote(name)) {
            name = base + ++number
        }
        return name
    }

    /** `[name]`, the type and the required options of the backend, empty for the user to fill. */
    private fun insertStub(name: String, provider: JSONObject) {
        val builder = StringBuilder()
        val current = configEdit.text
        if (current.isNotEmpty() && !current.endsWith("\n\n")) {
            builder.append(if (current.endsWith("\n")) "\n" else "\n\n")
        }
        builder.append("[").append(name).append("]\n")
        builder.append("type = ").append(provider.getString("Name")).append('\n')
        val options = provider.optJSONArray("Options")
        if (options != null) {
            for (index in 0 until options.length()) {
                val option = options.getJSONObject(index)
                if (option.optBoolean("Required") && !option.optBoolean("Advanced")) {
                    builder.append(option.getString("Name")).append(" = \n")
                }
            }
        }
        current.append(builder)
        configEdit.requestFocus()
        configEdit.setSelection(configEdit.text.length)
    }

    private fun onImportResult(uri: Uri?) {
        uri ?: return
        try {
            val text = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                .toString(Charsets.UTF_8)
            // Imported sections replace those of the same name in the text being edited.
            val message = RcloneConfig.validate(text)
            if (message != null) {
                throw IOException(message)
            }
            val editing = configEdit.text
            if (editing.isNotEmpty() && !editing.endsWith("\n")) {
                editing.append("\n")
            }
            editing.append("\n").append(text)
            // Two headers of one name would not validate, so the user sees the clash on saving.
        } catch (e: Exception) {
            Toast.makeText(this, e.message ?: e.toString(), Toast.LENGTH_LONG).show()
        }
    }

    private fun onExportResult(uri: Uri?) {
        uri ?: return
        try {
            contentResolver.openOutputStream(uri, "wt")!!.use {
                it.write(configEdit.text.toString().toByteArray())
            }
            Toast.makeText(this, R.string.rclone_editor_exported, Toast.LENGTH_SHORT).show()
        } catch (e: IOException) {
            Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
        }
    }
}
