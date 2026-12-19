/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AddButtonPositionTest {
    private val default = AddButtonStyle.Position.DEFAULT

    @Test
    fun defaultIsSavedAsDefault() {
        assertEquals("default", default.format())
        assertEquals(default, AddButtonStyle.Position.parse("default"))
    }

    @Test
    fun roundTrip() {
        for (corner in AddButtonStyle.Corner.entries) {
            val position = AddButtonStyle.Position(corner, 24, 120)
            assertEquals(position, AddButtonStyle.Position.parse(position.format()))
        }
    }

    @Test
    fun garbageAndOldFormatGiveTheDefault() {
        assertEquals(default, AddButtonStyle.Position.parse(""))
        assertEquals(default, AddButtonStyle.Position.parse("0.8700,0.9100"))
        assertEquals(default, AddButtonStyle.Position.parse("xx,1,2"))
        assertEquals(default, AddButtonStyle.Position.parse("br,a,2"))
    }

    @Test
    fun negativeDistancesAreZero() {
        assertEquals(
            AddButtonStyle.Position(AddButtonStyle.Corner.TOP_LEFT, 0, 5),
            AddButtonStyle.Position.parse("tl,-3,5")
        )
    }
}
