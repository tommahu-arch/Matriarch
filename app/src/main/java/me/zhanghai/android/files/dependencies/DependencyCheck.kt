/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.dependencies

import android.os.AsyncTask
import androidx.lifecycle.MutableLiveData
import java.io.File
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat
import org.json.JSONArray
import org.json.JSONObject

/**
 * What is compiled in, and what the last online check found. The check runs at most once a day
 * in the background (unless switched off in the settings) and when asked for on the screen; its
 * outcome is kept in `filesDir/dependency_check.json`.
 */
object DependencyCheck {
    class Snapshot(val checkedAt: Long, val results: List<DependencyResult>)

    private const val FILE_NAME = "dependency_check.json"
    private const val MAX_AGE_MILLIS = 24L * 60 * 60 * 1000

    val snapshotLiveData = MutableLiveData<Snapshot?>()

    val isCheckingLiveData = MutableLiveData(false)

    val progressLiveData = MutableLiveData<Pair<Int, Int>>()

    val errorLiveData = MutableLiveData<String?>()

    /** Whether something found online asks for action: an update or a vulnerability. */
    val hasWarningLiveData = MutableLiveData(false)

    /** The libraries compiled in, from the build. */
    val dependencies: List<Dependency> by lazy {
        try {
            val json = application.assets.open("dependencies.json").use {
                JSONArray(it.readBytes().toString(Charsets.UTF_8))
            }
            (0 until json.length()).map {
                val item = json.getJSONObject(it)
                Dependency(
                    item.getString("group"), item.getString("name"), item.getString("version"),
                    item.optBoolean("direct"),
                    item.optString("pin").takeIf { pin -> pin.isNotEmpty() && pin != "null" },
                    item.optString("note").takeIf { note -> note.isNotEmpty() && note != "null" },
                    item.optString("final").takeIf { it.isNotEmpty() && it != "null" },
                    item.optString("github").takeIf { it.isNotEmpty() && it != "null" }
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    @Volatile
    private var checking = false

    init {
        loadCache()
    }

    private fun file() = File(application.filesDir, FILE_NAME)

    private fun loadCache() {
        try {
            val file = file()
            if (!file.exists()) {
                return
            }
            val json = JSONObject(file.readText())
            val byKey = dependencies.associateBy { it.key }
            val results = json.getJSONArray("results").let { array ->
                (0 until array.length()).mapNotNull {
                    val item = array.getJSONObject(it)
                    val dependency = byKey["${item.getString("group")}:${item.getString("name")}"]
                        // A different build: its versions are what counts.
                        ?: return@mapNotNull null
                    if (dependency.version != item.getString("version")) {
                        return@mapNotNull null
                    }
                    val vulns = item.optJSONArray("vulnerabilities") ?: JSONArray()
                    DependencyResult(
                        dependency,
                        item.optString("latest").takeIf { s -> s.isNotEmpty() },
                        if (item.has("lastPublished")) item.getLong("lastPublished") else null,
                        item.optString("movedTo").takeIf { s -> s.isNotEmpty() },
                        (0 until vulns.length()).map { v ->
                            val vuln = vulns.getJSONObject(v)
                            Vulnerability(
                                vuln.getString("id"), vuln.optString("summary"),
                                vuln.optString("severity").takeIf { s -> s.isNotEmpty() },
                                vuln.optString("fixedIn").takeIf { s -> s.isNotEmpty() }
                            )
                        },
                        item.optString("error").takeIf { s -> s.isNotEmpty() }
                    )
                }
            }
            if (results.size == dependencies.size) {
                publish(Snapshot(json.getLong("checkedAt"), results))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun save(snapshot: Snapshot) {
        val results = JSONArray()
        snapshot.results.forEach { result ->
            val vulns = JSONArray()
            result.vulnerabilities.forEach {
                vulns.put(
                    JSONObject().put("id", it.id).put("summary", it.summary)
                        .put("severity", it.severity ?: "").put("fixedIn", it.fixedIn ?: "")
                )
            }
            results.put(
                JSONObject()
                    .put("group", result.dependency.group).put("name", result.dependency.name)
                    .put("version", result.dependency.version)
                    .put("latest", result.latest ?: "")
                    .apply { result.lastPublished?.let { put("lastPublished", it) } }
                    .put("movedTo", result.movedTo ?: "")
                    .put("vulnerabilities", vulns).put("error", result.error ?: "")
            )
        }
        file().writeText(
            JSONObject().put("checkedAt", snapshot.checkedAt).put("results", results).toString()
        )
    }

    private fun publish(snapshot: Snapshot) {
        // postValue() also works on the main thread, and keeps the order of the calls.
        snapshotLiveData.postValue(snapshot)
        val warning = snapshot.results.any { it.needsAttention }
        if (hasWarningLiveData.value != warning) {
            hasWarningLiveData.postValue(warning)
        }
    }

    /** The background check at app start: only when switched on and the last one is old. */
    fun checkIfStale() {
        if (!Settings.DEPENDENCY_CHECK.valueCompat) {
            return
        }
        val snapshot = snapshotLiveData.value
        if (snapshot == null || System.currentTimeMillis() - snapshot.checkedAt > MAX_AGE_MILLIS) {
            refresh()
        }
    }

    fun refresh() {
        if (checking) {
            return
        }
        checking = true
        isCheckingLiveData.postValue(true)
        errorLiveData.postValue(null)
        AsyncTask.THREAD_POOL_EXECUTOR.execute {
            try {
                val results = DependencyChecker.check(dependencies) { done, total ->
                    progressLiveData.postValue(done to total)
                }
                val snapshot = Snapshot(System.currentTimeMillis(), results)
                save(snapshot)
                publish(snapshot)
            } catch (e: Exception) {
                e.printStackTrace()
                errorLiveData.postValue(e.message ?: e.toString())
            } finally {
                checking = false
                isCheckingLiveData.postValue(false)
            }
        }
    }
}
