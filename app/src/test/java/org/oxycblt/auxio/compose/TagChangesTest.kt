/*
 * Copyright (c) 2026 wdlctrl
 * TagChangesTest.kt is part of akoue, a fork of Auxio.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.oxycblt.auxio.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagChangesTest {
    // ALBUM is shared by every selected track; ARTIST differs between them ("various").
    private val initial: Map<TagField, String?> =
        mapOf(TagField.ALBUM to "Kind of Blue", TagField.ARTIST to null, TagField.GENRE to "")

    @Test
    fun untouchedFormHasNoChanges() {
        val current = mapOf(TagField.ALBUM to "Kind of Blue", TagField.ARTIST to "")
        assertEquals(emptyMap<String, List<String>>(), tagChanges(initial, current))
    }

    @Test
    fun variousFieldLeftEmptyIsKept() {
        assertFalse(isTagChanged(TagField.ARTIST, initial, mapOf(TagField.ARTIST to "  ")))
    }

    @Test
    fun variousFieldTypedIsWrittenToAll() {
        val current =
            mapOf(TagField.ALBUM to "Kind of Blue", TagField.ARTIST to "Miles Davis; Coltrane")
        assertEquals(
            mapOf("ARTIST" to listOf("Miles Davis", "Coltrane")),
            tagChanges(initial, current),
        )
    }

    @Test
    fun sharedFieldClearedRemovesTag() {
        val current = mapOf(TagField.ALBUM to "", TagField.ARTIST to "")
        assertEquals(mapOf("ALBUM" to emptyList<String>()), tagChanges(initial, current))
    }

    @Test
    fun whitespaceOnlyEditIsNotAChange() {
        assertFalse(
            isTagChanged(TagField.ALBUM, initial, mapOf(TagField.ALBUM to " Kind of Blue ")),
        )
        assertTrue(isTagChanged(TagField.GENRE, initial, mapOf(TagField.GENRE to "Jazz")))
    }
}
