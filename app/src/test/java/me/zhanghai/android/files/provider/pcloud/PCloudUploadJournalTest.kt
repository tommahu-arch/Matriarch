/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PCloudUploadJournalTest {
    private lateinit var dir: File
    private lateinit var journal: PCloudUploadJournal

    @Before
    fun setUp() {
        dir = kotlin.io.path.createTempDirectory("journal-test").toFile()
        journal = PCloudUploadJournal(dir)
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun temp(name: String, size: Int): File =
        File(dir, name).apply { writeBytes(ByteArray(size) { 7 }) }

    @Test
    fun beginAndRemoveRoundTripOddNames() {
        val id = journal.begin(
            "upload1.tmp", "pcloud://123@api.pcloud.com/a%20b/C%C3%A9.txt", "Cé\tx\ny.txt", 42, "ab".repeat(20)
        )
        val entry = PCloudUploadJournal(dir).entries().single()
        assertEquals(id, entry.id)
        assertEquals("upload1.tmp", entry.tempName)
        assertEquals("pcloud://123@api.pcloud.com/a%20b/C%C3%A9.txt", entry.uri)
        assertEquals("Cé\tx\ny.txt", entry.name)
        assertEquals(42L, entry.size)
        journal.remove(id)
        assertTrue(journal.entries().isEmpty())
        assertFalse(File(dir, PCloudUploadJournal.FILE_NAME).exists())
    }

    @Test
    fun validEntriesDropsMissingShortAndOldOnesAndWipesTheirFiles() {
        temp("good.tmp", 10)
        temp("short.tmp", 5)
        temp("old.tmp", 10)
        val good = journal.begin("good.tmp", "u", "good", 10, "s")
        journal.begin("short.tmp", "u", "short", 10, "s")
        journal.begin("missing.tmp", "u", "missing", 10, "s")
        val old = journal.begin("old.tmp", "u", "old", 10, "s")
        val wiped = mutableListOf<String>()
        // Everything is "now"; the old one is judged by moving the clock forward only for it.
        val firstPass = journal.validEntries(maxAgeMillis = 1000, now = System.currentTimeMillis()) { wiped += it.name }
        assertEquals(setOf(good, old), firstPass.map { it.id }.toSet())
        assertEquals(setOf("short.tmp"), wiped.toSet())
        wiped.clear()
        val later = journal.validEntries(maxAgeMillis = 1000, now = System.currentTimeMillis() + 10_000) { wiped += it.name }
        assertTrue(later.isEmpty())
        assertEquals(setOf("good.tmp", "old.tmp"), wiped.toSet())
        assertTrue(journal.entries().isEmpty())
    }

    @Test
    fun brokenLinesAreIgnored() {
        File(dir, PCloudUploadJournal.FILE_NAME).writeText("garbage\nonly\tthree\tfields\n")
        assertTrue(journal.entries().isEmpty())
    }
}
