/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.dependencies

/** A library compiled into the app, as listed by the build in `assets/dependencies.json`. */
data class Dependency(
    val group: String,
    val name: String,
    val version: String,
    val direct: Boolean,
    /** Why the version is held back on purpose, if it is. */
    val pin: String?,
    /** What the library is for, what could replace it and how hard that is. */
    val note: String? = null,
    /** Why a library nobody has published in years is complete rather than abandoned, if it is. */
    val finalReason: String? = null,
    /** `owner/repo` on GitHub for native components that are not in a Maven repository. */
    val githubRepo: String? = null
) {
    val key: String
        get() = "$group:$name"
}

data class Vulnerability(
    val id: String,
    val summary: String,
    val severity: String?,
    val fixedIn: String?
)

enum class DependencyStatus {
    VULNERABLE, OBSOLETE, UPDATE, HELD_BACK, UNKNOWN, FINAL, UP_TO_DATE
}

class DependencyResult(
    val dependency: Dependency,
    val latest: String?,
    /** When the library last published anything, in epoch milliseconds. */
    val lastPublished: Long?,
    /** `group:name` this library has moved to, if its latest POM says so. */
    val movedTo: String?,
    val vulnerabilities: List<Vulnerability>,
    val error: String?
) {
    val hasNewer: Boolean =
        latest != null && !VersionComparator.isCommit(dependency.version) &&
            VersionComparator.compare(latest, dependency.version) > 0

    val isStale: Boolean =
        !hasNewer && lastPublished != null &&
            System.currentTimeMillis() - lastPublished > STALE_MILLIS

    val status: DependencyStatus
        get() = when {
            vulnerabilities.isNotEmpty() -> DependencyStatus.VULNERABLE
            movedTo != null -> DependencyStatus.OBSOLETE
            isStale && dependency.finalReason != null -> DependencyStatus.FINAL
            isStale -> DependencyStatus.OBSOLETE
            // A commit build cannot be compared with releases, but a recorded reason makes it a decision.
            VersionComparator.isCommit(dependency.version) && dependency.pin != null ->
                DependencyStatus.HELD_BACK
            hasNewer && dependency.pin == null -> DependencyStatus.UPDATE
            hasNewer -> DependencyStatus.HELD_BACK
            latest == null || VersionComparator.isCommit(dependency.version) ->
                DependencyStatus.UNKNOWN
            else -> DependencyStatus.UP_TO_DATE
        }

    /** What the warning in the drawer is about: something to act on. */
    val needsAttention: Boolean
        get() = status == DependencyStatus.VULNERABLE || status == DependencyStatus.UPDATE

    companion object {
        /** No release for three years. */
        const val STALE_MILLIS = 3L * 365 * 24 * 60 * 60 * 1000
    }
}
