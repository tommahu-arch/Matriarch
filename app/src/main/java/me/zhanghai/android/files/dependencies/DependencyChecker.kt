/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.dependencies

import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Looks the libraries up online: the newest release in the Maven repositories (Google, Maven Central
 * and JitPack publish `maven-metadata.xml`), a move to another coordinate in the newest POM, and
 * known vulnerabilities at OSV (https://osv.dev). Nothing is sent but library names and versions.
 */
object DependencyChecker {
    private const val GOOGLE = "https://dl.google.com/dl/android/maven2"
    private const val CENTRAL = "https://repo1.maven.org/maven2"
    private const val JITPACK = "https://jitpack.io"
    private const val OSV = "https://api.osv.dev/v1"
    private const val USER_AGENT = "Matriarch-dependency-check"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun check(
        dependencies: List<Dependency>,
        onProgress: (done: Int, total: Int) -> Unit
    ): List<DependencyResult> {
        val pool = Executors.newFixedThreadPool(8)
        try {
            val lookups = dependencies.map { dependency ->
                pool.submit(Callable { lookUp(dependency) })
            }
            val vulnerabilities = try {
                findVulnerabilities(dependencies, pool)
            } catch (e: Exception) {
                e.printStackTrace()
                emptyMap()
            }
            return dependencies.mapIndexed { index, dependency ->
                val lookup = lookups[index].get()
                onProgress(index + 1, dependencies.size)
                DependencyResult(
                    dependency, lookup.latest, lookup.lastPublished, lookup.movedTo,
                    vulnerabilities[dependency.key].orEmpty(), lookup.error
                )
            }
        } finally {
            pool.shutdownNow()
        }
    }

    private class Lookup(
        val latest: String?,
        val lastPublished: Long?,
        val movedTo: String?,
        val error: String?
    )

    private fun repositoriesOf(group: String): List<String> =
        when {
            group.startsWith("androidx.") || group.startsWith("com.google.android.") ||
                group.startsWith("com.android.") -> listOf(GOOGLE, CENTRAL)
            group.startsWith("com.github.") -> listOf(JITPACK, CENTRAL)
            else -> listOf(CENTRAL, GOOGLE, JITPACK)
        }

    /** The newest release of a native component, from GitHub (only the repository name is sent). */
    private fun lookUpGitHub(dependency: Dependency, repo: String): Lookup =
        try {
            val body = get("https://api.github.com/repos/$repo/releases/latest")
            if (body == null) {
                Lookup(null, null, null, "No release found for $repo")
            } else {
                val json = JSONObject(body)
                val tag = json.getString("tag_name").removePrefix("v")
                val published = json.optString("published_at").takeIf { it.isNotEmpty() }?.let {
                    try {
                        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                            .apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(it)?.time
                    } catch (e: Exception) {
                        null
                    }
                }
                Lookup(tag, published, null, null)
            }
        } catch (e: Exception) {
            Lookup(null, null, null, e.message ?: e.toString())
        }

    private fun lookUp(dependency: Dependency): Lookup {
        dependency.githubRepo?.let { return lookUpGitHub(dependency, it) }
        val path = "${dependency.group.replace('.', '/')}/${dependency.name}"
        var error: String? = null
        for (repository in repositoriesOf(dependency.group)) {
            val metadata = try {
                get("$repository/$path/maven-metadata.xml") ?: continue
            } catch (e: IOException) {
                error = e.message ?: e.toString()
                continue
            }
            val versions = Regex("<version>([^<]+)</version>").findAll(metadata)
                .map { it.groupValues[1].trim() }.toList()
            val includePreReleases = VersionComparator.isPreRelease(dependency.version)
            // Guava's flavours are separate lines: 33.0.0-android and 33.0.0-jre.
            val flavor = Regex("-(android|jre)$").find(dependency.version)?.value
            val latest = versions
                .filter { includePreReleases || !VersionComparator.isPreRelease(it) }
                .filter { flavor == null || it.endsWith(flavor) }
                .maxWithOrNull(VersionComparator)
            val lastPublished = Regex("<lastUpdated>(\\d{14})</lastUpdated>").find(metadata)
                ?.let { parseTimestamp(it.groupValues[1]) }
            val movedTo = if (dependency.direct && latest != null && repository == CENTRAL) {
                findRelocation(dependency, path, latest)
            } else {
                null
            }
            return Lookup(latest, lastPublished, movedTo, null)
        }
        return Lookup(null, null, null, error ?: "Not found in Google, Maven Central or JitPack")
    }

    private fun findRelocation(dependency: Dependency, path: String, latest: String): String? {
        val pom = try {
            get("$CENTRAL/$path/$latest/${dependency.name}-$latest.pom")
        } catch (e: IOException) {
            null
        } ?: return null
        val relocation = Regex("<relocation>(.*?)</relocation>", RegexOption.DOT_MATCHES_ALL)
            .find(pom)?.groupValues?.get(1) ?: return null
        val group = Regex("<groupId>([^<]+)</groupId>").find(relocation)?.groupValues?.get(1)
            ?: dependency.group
        val name = Regex("<artifactId>([^<]+)</artifactId>").find(relocation)?.groupValues?.get(1)
            ?: dependency.name
        return "$group:$name"
    }

    private fun parseTimestamp(value: String): Long? =
        try {
            SimpleDateFormat("yyyyMMddHHmmss", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(value)?.time
        } catch (e: Exception) {
            null
        }

    /** The body, or null for 404. */
    private fun get(url: String): String? {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            if (response.code == 404) {
                return null
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} for $url")
            }
            return response.body.string()
        }
    }

    private fun findVulnerabilities(
        dependencies: List<Dependency>,
        pool: java.util.concurrent.ExecutorService
    ): Map<String, List<Vulnerability>> {
        // Native components have no Maven coordinates, so OSV cannot be asked about them.
        val queried = dependencies.filter { it.githubRepo == null && !VersionComparator.isCommit(it.version) }
        val queries = JSONArray()
        queried.forEach {
            queries.put(
                JSONObject()
                    .put("package", JSONObject().put("name", it.key).put("ecosystem", "Maven"))
                    .put("version", it.version)
            )
        }
        val body = JSONObject().put("queries", queries).toString()
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("$OSV/querybatch").post(body)
            .header("User-Agent", USER_AGENT).build()
        val results = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("OSV: HTTP ${response.code}")
            }
            JSONObject(response.body.string()).getJSONArray("results")
        }
        val idsByKey = mutableMapOf<String, List<String>>()
        queried.forEachIndexed { index, dependency ->
            val vulns = results.optJSONObject(index)?.optJSONArray("vulns") ?: return@forEachIndexed
            idsByKey[dependency.key] =
                (0 until vulns.length()).map { vulns.getJSONObject(it).getString("id") }
        }
        val details = idsByKey.values.flatten().distinct().associateWith { id ->
            pool.submit(Callable {
                try {
                    get("$OSV/vulns/$id")?.let { JSONObject(it) }
                } catch (e: Exception) {
                    null
                }
            })
        }
        return queried.mapNotNull { dependency ->
            val ids = idsByKey[dependency.key] ?: return@mapNotNull null
            val list = ids.mapNotNull { id ->
                val json = details.getValue(id).get()
                if (json?.has("withdrawn") == true) {
                    null
                } else {
                    toVulnerability(id, json, dependency)
                }
            }
            if (list.isEmpty()) null else dependency.key to list
        }.toMap()
    }

    private fun toVulnerability(id: String, json: JSONObject?, dependency: Dependency): Vulnerability {
        if (json == null) {
            return Vulnerability(id, "", null, null)
        }
        val summary = json.optString("summary").ifEmpty {
            json.optString("details").lineSequence().firstOrNull().orEmpty()
        }.take(200)
        val severity = json.optJSONObject("database_specific")?.optString("severity")
            ?.takeIf { it.isNotEmpty() }
        val fixed = mutableListOf<String>()
        val affected = json.optJSONArray("affected")
        for (i in 0 until (affected?.length() ?: 0)) {
            val entry = affected!!.getJSONObject(i)
            if (entry.optJSONObject("package")?.optString("name") != dependency.key) {
                continue
            }
            val ranges = entry.optJSONArray("ranges") ?: continue
            for (j in 0 until ranges.length()) {
                val events = ranges.getJSONObject(j).optJSONArray("events") ?: continue
                for (k in 0 until events.length()) {
                    events.getJSONObject(k).optString("fixed").takeIf { it.isNotEmpty() }
                        ?.let { fixed += it }
                }
            }
        }
        val fixedIn = fixed.filter { VersionComparator.compare(it, dependency.version) > 0 }
            .minWithOrNull(VersionComparator)
        return Vulnerability(id, summary, severity, fixedIn)
    }
}
