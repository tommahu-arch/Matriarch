/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.Toolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.valueCompat
import me.zhanghai.android.files.storage.Storages
import me.zhanghai.android.files.storage.RcloneRemote
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.app.AppActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.CountDownLatch

/**
 * Makes a remote of the config from rclone's own description of its options (`config/providers`),
 * then runs rclone's configuration steps: the questions it still has are asked in dialogs, and
 * a sign-in is done in the user's web browser, with rclone's local server (127.0.0.1:53682)
 * collecting the answer.
 */
class RcloneWizardActivity : AppActivity() {
    private lateinit var content: LinearLayout

    private var providers: List<JSONObject> = emptyList()
    private var provider: JSONObject? = null

    /** What the user entered, kept when the fields are rebuilt (provider-dependent options). */
    private val values = linkedMapOf<String, String>()
    private val fieldViews = linkedMapOf<String, TextInputLayout>()
    private var nameEdit: TextInputEditText? = null
    private var showAdvanced = false

    private var isWorking = false
    private var statusText: TextView? = null
    private var openedUrl: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Passwords and tokens are on this screen: no screenshots, and a blank preview in the recent apps.
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE
        )
        setContentView(R.layout.rclone_wizard_activity)
        setSupportActionBar(findViewById<Toolbar>(R.id.toolbar))
        setTitle(R.string.rclone_wizard_title)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        content = findViewById(R.id.content)
        RcloneServers.hold()
        val reconnectName = intent.getStringExtra(EXTRA_RECONNECT_NAME)
        if (reconnectName != null) {
            // An existing remote signs in again (a copy made for another account, or a lost token).
            runFlow(
                reconnectName, "config/update",
                JSONObject().put("name", reconnectName)
                    .put("parameters", JSONObject().put("config_refresh_token", "true"))
                    .put("opt", JSONObject().put("nonInteractive", true).put("obscure", true)),
                deleteOnFailure = intent.getBooleanExtra(EXTRA_DELETE_ON_FAILURE, false)
            )
            return
        }
        Thread {
            try {
                val array = Rclone.call("config/providers").getJSONArray("providers")
                val list = (0 until array.length()).map { array.getJSONObject(it) }
                    .filter { !it.optBoolean("Hide") }
                    .sortedBy { it.getString("Description").lowercase() }
                runOnUiThread {
                    providers = list
                    showProviders()
                }
            } catch (e: IOException) {
                runOnUiThread { fail(e) }
            }
        }.start()
    }

    override fun onDestroy() {
        RcloneServers.release()
        // A sign-in that nobody waits for any more must not keep the port.
        if (isWorking) {
            Thread { try { Rclone.call("config/oauthstop") } catch (e: IOException) {} }.start()
        }

        super.onDestroy()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        if (item.itemId == android.R.id.home) {
            finish()
            true
        } else {
            super.onOptionsItemSelected(item)
        }

    // Step 1: which backend.

    private fun showProviders() {
        content.removeAllViews()
        for (item in providers) {
            val description = item.getString("Description")
            val short = if (description.length > 70) description.take(67) + "…" else description
            content.addView(TextView(this).apply {
                text = "$short\n${item.getString("Name")}"
                textSize = 16f
                val pad = (12 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad, pad, pad)
                val attrs = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
                background = attrs.getDrawable(0)
                attrs.recycle()
                setOnClickListener { chooseProvider(item) }
            })
        }
    }

    private fun chooseProvider(item: JSONObject) {
        provider = item
        values.clear()
        showAdvanced = false
        buildForm()
    }

    // Step 2: the options.

    /** Options shown by default: not advanced, not hidden, and fitting the chosen `provider`. */
    private fun visibleOptions(): List<JSONObject> {
        val options = provider!!.optJSONArray("Options") ?: JSONArray()
        val chosenProvider = values["provider"] ?: ""
        return (0 until options.length()).map { options.getJSONObject(it) }.filter {
            it.optInt("Hide") == 0 && (showAdvanced || !it.optBoolean("Advanced"))
                && matchesProvider(it.optString("Provider"), chosenProvider)
        }
    }

    /** rclone's `Provider` rule of an option: "A,B" shows for those, "!A,B" for all others. */
    private fun matchesProvider(rule: String, chosen: String): Boolean {
        if (rule.isEmpty()) {
            return true
        }
        val negate = rule.startsWith("!")
        val names = rule.removePrefix("!").split(',')
        return (chosen in names) != negate
    }

    private fun buildForm() {
        content.removeAllViews()
        fieldViews.clear()
        val item = provider!!
        content.addView(heading("${item.getString("Description")} (${item.getString("Name")})"))

        val nameLayout = textLayout(getString(R.string.rclone_wizard_name), false)
        val name = nameEdit?.text?.toString() ?: uniqueName(item.getString("Name"))
        nameEdit = nameLayout.editText as TextInputEditText
        nameEdit!!.setText(name)
        content.addView(nameLayout)

        for (option in visibleOptions()) {
            content.addView(optionView(option))
        }
        content.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(if (showAdvanced) R.string.rclone_wizard_hide_advanced else R.string.rclone_wizard_show_advanced)
            setOnClickListener {
                showAdvanced = !showAdvanced
                buildForm()
            }
        }, margins())
        content.addView(MaterialButton(this).apply {
            setText(R.string.rclone_wizard_create)
            setOnClickListener { create() }
        }, margins())
    }

    private fun heading(text: String) = TextView(this).apply {
        this.text = text
        textSize = 18f
        setPadding(0, 0, 0, (8 * resources.displayMetrics.density).toInt())
    }

    private fun margins() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = (12 * resources.displayMetrics.density).toInt() }

    private fun textLayout(hint: String, dropdown: Boolean): TextInputLayout {
        val layout = TextInputLayout(
            this, null,
            if (dropdown) com.google.android.material.R.attr.textInputOutlinedExposedDropdownMenuStyle
            else com.google.android.material.R.attr.textInputOutlinedStyle
        )
        layout.hint = hint
        layout.layoutParams = margins()
        val edit = if (dropdown) MaterialAutoCompleteTextView(layout.context)
        else TextInputEditText(layout.context)
        // TextInputLayout is a LinearLayout.
        layout.addView(edit, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return layout
    }

    private fun optionView(option: JSONObject): View {
        val key = option.getString("Name")
        val required = option.optBoolean("Required")
        val hint = if (required) "$key *" else key
        val help = option.optString("Help").trim().substringBefore("\n\n").replace("\n", " ")
        val default = option.optString("DefaultStr").takeIf { it != "null" } ?: ""
        val examples = option.optJSONArray("Examples")
        val isBool = option.optString("Type") == "bool"

        if (isBool) {
            val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val switch = MaterialSwitch(this).apply {
                text = key
                isChecked = (values[key] ?: default) == "true"
                setOnCheckedChangeListener { _, checked ->
                    values[key] = checked.toString()
                    if (key == "provider") buildForm()
                }
            }
            container.addView(switch)
            container.addView(TextView(this).apply { text = help; textSize = 12f })
            container.layoutParams = margins()
            return container
        }

        val dropdown = examples != null && examples.length() > 0
        val layout = textLayout(hint, dropdown)
        layout.helperText = if (help.length > 220) help.take(217) + "…" else help
        layout.placeholderText = default.takeIf { it.isNotEmpty() }
        val edit = layout.editText!!
        if (option.optBoolean("IsPassword")) {
            layout.endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
            edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        } else {
            edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        if (dropdown) {
            val labels = (0 until examples!!.length()).map {
                val example = examples.getJSONObject(it)
                val value = example.optString("Value")
                val exampleHelp = example.optString("Help").substringBefore("\n")
                if (exampleHelp.isEmpty()) value else "$value — $exampleHelp"
            }
            val rawValues = (0 until examples.length()).map { examples.getJSONObject(it).optString("Value") }
            (edit as MaterialAutoCompleteTextView).setAdapter(
                ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, labels)
            )
            edit.setOnItemClickListener { _, _, position, _ ->
                edit.setText(rawValues[position], false)
                values[key] = rawValues[position]
                if (key == "provider") buildForm()
            }
            if (option.optBoolean("Exclusive")) {
                edit.inputType = InputType.TYPE_NULL
            }
        }
        edit.setText(values[key] ?: "")
        edit.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                values[key] = s.toString()
            }
        })
        fieldViews[key] = layout
        return layout
    }

    private fun uniqueName(base: String): String {
        val existing = RcloneConfig.readRemotes().map { it.name }.toSet()
        var name = base
        var number = 1
        while (name in existing) {
            name = base + ++number
        }
        return name
    }

    // Step 3: create, answering rclone's questions.

    private fun create() {
        val name = nameEdit!!.text.toString().trim()
        if (!Regex("[A-Za-z0-9_.+-]+").matches(name)) {
            nameEdit!!.error = getString(R.string.rclone_wizard_name_invalid)
            return
        }
        if (RcloneConfig.exists(name)) {
            nameEdit!!.error = getString(R.string.rclone_editor_remote_name_taken_format, name)
            return
        }
        var firstMissing: TextInputLayout? = null
        val shown = visibleOptions()
        val parameters = JSONObject()
        for (option in shown) {
            val key = option.getString("Name")
            val value = values[key]?.trim() ?: ""
            if (option.optBoolean("Required") && value.isEmpty()
                && option.optString("DefaultStr").let { it.isEmpty() || it == "null" }) {
                fieldViews[key]?.error = getString(R.string.rclone_wizard_required)
                if (firstMissing == null) firstMissing = fieldViews[key]
                continue
            }
            // Only what differs from rclone's default is written to the config.
            if (value.isNotEmpty() && value != option.optString("DefaultStr")) {
                parameters.put(key, value)
            }
        }
        if (firstMissing != null) {
            firstMissing.requestFocus()
            return
        }
        val type = provider!!.getString("Name")
        runFlow(
            name, "config/create",
            JSONObject().put("name", name).put("type", type).put("parameters", parameters)
                .put("opt", JSONObject().put("nonInteractive", true).put("obscure", true)),
            deleteOnFailure = true
        )
    }

    /** Runs [method] and answers the questions it returns until rclone is done. */
    private fun runFlow(name: String, method: String, params: JSONObject, deleteOnFailure: Boolean) {
        isWorking = true
        content.removeAllViews()
        statusText = TextView(this).apply {
            textSize = 16f
            setText(R.string.rclone_wizard_working)
        }
        content.addView(statusText)
        Thread {
            try {
                var answer = callWatchingSignIn(method, params)
                while (answer.optString("State").isNotEmpty()) {
                    val result = askQuestion(
                        answer.optJSONObject("Option"), answer.optString("Error")
                    ) ?: throw IOException("Cancelled")
                    answer = callWatchingSignIn("config/update", JSONObject()
                        .put("name", name).put("parameters", JSONObject())
                        .put("opt", JSONObject().put("nonInteractive", true).put("obscure", true)
                            .put("continue", true).put("state", answer.getString("State"))
                            .put("result", result)))
                }
                if (answer.optString("Error").isNotEmpty()) {
                    throw IOException(answer.getString("Error"))
                }
                // A server that is running keeps the old sign-in of a remote that signed in again.
                RcloneServers.stopAll()
                // The remote gets its drawer entry unless it already has one (signing in again keeps it).
                if (Settings.STORAGES.valueCompat.filterIsInstance<RcloneRemote>().none { it.remoteName == name }) {
                    Storages.addOrReplace(RcloneRemote(null, null, name, ""))
                }
                runOnUiThread {
                    isWorking = false
                    Toast.makeText(
                        this, getString(R.string.rclone_wizard_done_format, name), Toast.LENGTH_LONG
                    ).show()
                    finish()
                }
            } catch (e: IOException) {
                // A half-made remote (e.g. a cancelled sign-in) is removed again.
                if (deleteOnFailure) {
                    try { Rclone.call("config/delete", JSONObject().put("name", name)) } catch (_: IOException) {}
                }
                runOnUiThread {
                    isWorking = false
                    fail(e)
                }
            }
        }.start()
    }

    /** Makes the call while watching for a sign-in that rclone starts and waits for. */
    private fun callWatchingSignIn(method: String, params: JSONObject): JSONObject {
        val watcher = Thread {
            try {
                while (!Thread.currentThread().isInterrupted) {
                    val status = Rclone.call("config/oauthstatus")
                    val url = status.optString("authUrl")
                    if (status.optString("status") == "running" && url.isNotEmpty()
                        && url != openedUrl) {
                        openedUrl = url
                        runOnUiThread { openBrowser(url) }
                    }
                    Thread.sleep(400)
                }
            } catch (_: InterruptedException) {
            } catch (_: IOException) {
            }
        }
        watcher.start()
        try {
            return Rclone.call(method, params)
        } finally {
            watcher.interrupt()
            openedUrl = null
        }
    }

    private fun openBrowser(url: String) {
        statusText?.setText(R.string.rclone_wizard_waiting_browser)
        // A button to try again or to give up.
        if (content.childCount == 1) {
            content.addView(MaterialButton(this).apply {
                setText(R.string.rclone_wizard_open_browser)
                setOnClickListener { openBrowser(url) }
            }, margins())
            content.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                setText(R.string.rclone_wizard_cancel)
                setOnClickListener {
                    Thread { try { Rclone.call("config/oauthstop") } catch (_: IOException) {} }.start()
                }
            }, margins())
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            statusText?.text = getString(R.string.rclone_wizard_no_browser, url)
        }
    }

    /** Asks a question of rclone on the main thread; null if the user cancelled. */
    private fun askQuestion(option: JSONObject?, error: String): String? {
        if (option == null) {
            return ""
        }
        // This question only decides whether rclone opens a browser; there always is one here.
        if (option.optString("Name") == "config_is_local") {
            return "true"
        }
        val latch = CountDownLatch(1)
        var result: String? = null
        runOnUiThread {
            val help = option.optString("Help").trim()
            val message = if (error.isEmpty()) help
            else getString(R.string.rclone_wizard_question_error_format, error, help)
            val examples = option.optJSONArray("Examples")
            val builder = MaterialAlertDialogBuilder(this)
                .setTitle(option.optString("Name"))
                .setCancelable(false)
                .setNegativeButton(android.R.string.cancel) { _, _ -> latch.countDown() }
            val isBool = option.optString("Type") == "bool"
            if (isBool) {
                // A message and a list do not show together in a dialog, so yes/no are buttons.
                builder.setMessage(message)
                    .setPositiveButton(R.string.rclone_wizard_yes) { _, _ ->
                        result = "true"
                        latch.countDown()
                    }
                    .setNeutralButton(R.string.rclone_wizard_no) { _, _ ->
                        result = "false"
                        latch.countDown()
                    }
            } else if (option.optBoolean("Exclusive") && examples != null && examples.length() > 0) {
                val labels = (0 until examples.length()).map {
                    val example = examples.getJSONObject(it)
                    val exampleHelp = example.optString("Help").substringBefore("\n")
                    example.optString("Value").ifEmpty { "(empty)" } +
                        if (exampleHelp.isEmpty()) "" else " — $exampleHelp"
                }
                val pad = (24 * resources.displayMetrics.density).toInt()
                val list = android.widget.ListView(this).apply {
                    adapter = ArrayAdapter(
                        this@RcloneWizardActivity, android.R.layout.simple_list_item_1, labels
                    )
                }
                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(pad, pad / 2, pad, 0)
                    if (message.isNotEmpty()) {
                        addView(TextView(this@RcloneWizardActivity).apply { text = message })
                    }
                    addView(list)
                }
                builder.setView(box)
                val dialogHolder = arrayOfNulls<androidx.appcompat.app.AlertDialog>(1)
                list.setOnItemClickListener { _, _, which, _ ->
                    result = examples.getJSONObject(which).optString("Value")
                    dialogHolder[0]?.dismiss()
                    latch.countDown()
                }
                dialogHolder[0] = builder.show()
                return@runOnUiThread
            } else {
                val edit = EditText(this).apply {
                    setText(option.optString("DefaultStr").takeIf { it != "null" } ?: "")
                    if (option.optBoolean("IsPassword")) {
                        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    }
                }
                val pad = (24 * resources.displayMetrics.density).toInt()
                builder.setMessage(message)
                    .setView(FrameLayout(this).apply {
                        setPadding(pad, 0, pad, 0)
                        addView(edit)
                    })
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        result = edit.text.toString()
                        latch.countDown()
                    }
            }
            builder.show()
        }
        latch.await()
        return result
    }

    companion object {
        const val EXTRA_RECONNECT_NAME = "me.zhanghai.android.files.rclone.extra.RECONNECT_NAME"
        const val EXTRA_DELETE_ON_FAILURE = "me.zhanghai.android.files.rclone.extra.DELETE_ON_FAILURE"
    }

    private fun fail(e: IOException) {
        content.removeAllViews()
        content.addView(TextView(this).apply {
            textSize = 16f
            text = getString(R.string.rclone_wizard_failed_format, e.message)
        })
    }
}
