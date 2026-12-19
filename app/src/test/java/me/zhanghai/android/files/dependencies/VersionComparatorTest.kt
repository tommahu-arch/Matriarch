/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.dependencies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {
    private fun cmp(a: String, b: String) = Integer.signum(VersionComparator.compare(a, b))

    @Test
    fun numbersCompareAsNumbers() {
        assertEquals(1, cmp("1.10", "1.9"))
        assertEquals(1, cmp("0.50.0", "0.41.2"))
        assertEquals(-1, cmp("0.40.0", "0.41.2"))
        assertEquals(0, cmp("1.0", "1.0.0"))
        assertEquals(1, cmp("1.0.1", "1.0"))
    }

    @Test
    fun qualifiersComeBeforeTheRelease() {
        assertEquals(-1, cmp("1.0-rc1", "1.0"))
        assertEquals(-1, cmp("1.0-alpha01", "1.0-beta01"))
        assertEquals(-1, cmp("1.0-beta01", "1.0-rc01"))
        assertEquals(1, cmp("1.0.1", "1.0-rc1"))
        assertEquals(-1, cmp("1.8.0-rc01", "1.8.0"))
    }

    @Test
    fun aLeadingVIsIgnoredAndFlavoursHoldTogether() {
        assertEquals(0, cmp("v2.0.0", "2.0.0"))
        assertEquals(-1, cmp("33.7.1-android", "33.8.0-android"))
    }

    @Test
    fun recognisesPreReleasesAndCommits() {
        assertTrue(VersionComparator.isPreRelease("1.6.0-alpha03"))
        assertTrue(VersionComparator.isPreRelease("2.0.0-RC1"))
        assertFalse(VersionComparator.isPreRelease("1.8.0"))
        assertTrue(VersionComparator.isCommit("02fe1a95e6b86e323bec3784d7d2fe2d4081dde6"))
        assertFalse(VersionComparator.isCommit("1.0.0"))
    }

    @Test
    fun statusFollowsTheFindings() {
        val dependency = Dependency("g", "a", "1.0", true, null)
        fun status(latest: String?, vulns: List<Vulnerability> = emptyList(), pin: String? = null) =
            DependencyResult(dependency.copy(pin = pin), latest, null, null, vulns, null).status
        assertEquals(DependencyStatus.UP_TO_DATE, status("1.0"))
        assertEquals(DependencyStatus.UPDATE, status("1.1"))
        assertEquals(DependencyStatus.HELD_BACK, status("1.1", pin = "because"))
        assertEquals(DependencyStatus.UNKNOWN, status(null))
        assertEquals(
            DependencyStatus.VULNERABLE, status("1.1", listOf(Vulnerability("GHSA-x", "", null, null)))
        )
    }
}
