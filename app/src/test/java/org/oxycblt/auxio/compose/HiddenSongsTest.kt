/*
 * Copyright (c) 2026 wdlctrl
 * HiddenSongsTest.kt is part of akoue, a fork of Auxio.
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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenSongsTest {
    private data class Track(val uid: String, val path: String)

    private fun hidden(vararg entries: Pair<String, String>) =
        hiddenMatcher<Track>(
            entries.map { (uid, path) -> HiddenSongs.Entry(uid, path, "", "") },
            { it.uid },
            { it.path },
        )

    @Test
    fun matchesByUidOrPath() {
        val isHidden = hidden("a" to "1", "b" to "2")
        assertTrue(isHidden(Track("a", "1")))
        // Moved file.
        assertTrue(isHidden(Track("a", "9")))
        // Edited tags.
        assertTrue(isHidden(Track("z", "2")))
        assertFalse(isHidden(Track("z", "9")))
    }

    @Test
    fun uidAndPath_areNotMixedUp() {
        assertFalse(hidden("a" to "1")(Track("1", "a")))
    }

    @Test
    fun emptyList_hidesNothing() {
        assertFalse(hidden()(Track("", "")))
    }
}
