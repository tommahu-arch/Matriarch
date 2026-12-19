/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.dependencies

/** Compares Maven style versions: `1.10 > 1.9`, `1.0 > 1.0-rc1`, a leading `v` is ignored. */
object VersionComparator : Comparator<String> {
    private val TOKEN = Regex("\\d+|[A-Za-z]+")
    private val PRE_RELEASE =
        Regex("(?i)(alpha|beta|rc|snapshot|preview|dev|eap|pre|[-.]m\\d|[-.]cr\\d|[-.]b\\d)")
    private val COMMIT = Regex("[0-9a-f]{40}")

    fun isPreRelease(version: String): Boolean = PRE_RELEASE.containsMatchIn(version)

    /** JitPack builds of a commit: there is nothing to compare. */
    fun isCommit(version: String): Boolean = COMMIT.matches(version)

    /** Ranks qualifiers; anything unknown counts as a release. */
    private fun rank(qualifier: String): Int =
        when (qualifier.lowercase()) {
            "snapshot", "dev" -> -5
            "alpha", "a" -> -4
            "beta", "b" -> -3
            "m", "milestone", "preview", "eap", "pre" -> -2
            "rc", "cr" -> -1
            else -> 0
        }

    override fun compare(a: String, b: String): Int {
        val left = TOKEN.findAll(a.removePrefix("v").removePrefix("V")).map { it.value }.toList()
        val right = TOKEN.findAll(b.removePrefix("v").removePrefix("V")).map { it.value }.toList()
        for (index in 0 until maxOf(left.size, right.size)) {
            val x = left.getOrNull(index)
            val y = right.getOrNull(index)
            val result = compareTokens(x, y)
            if (result != 0) {
                return result
            }
        }
        return 0
    }

    private fun compareTokens(x: String?, y: String?): Int {
        val xNumber = x?.toBigIntegerOrNull()
        val yNumber = y?.toBigIntegerOrNull()
        return when {
            // A missing token is 0, or a plain release when compared with a qualifier.
            x == null && yNumber != null -> (java.math.BigInteger.ZERO).compareTo(yNumber)
            y == null && xNumber != null -> xNumber.compareTo(java.math.BigInteger.ZERO)
            x == null -> 0.compareTo(rank(y!!))
            y == null -> rank(x).compareTo(0)
            xNumber != null && yNumber != null -> xNumber.compareTo(yNumber)
            xNumber != null -> 1
            yNumber != null -> -1
            else -> rank(x).compareTo(rank(y))
        }
    }
}
