/*
 * Copyright (c) 2026 wdlctrl
 * PlaylistRelinkTest.kt is part of akoue, a fork of Auxio.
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
package org.oxycblt.auxio.edit

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistRelinkTest {
    private data class Track(val uid: String, val path: String)

    private fun plan(library: List<Track>, vararg fixes: PlaylistRelink.Fix<String>) =
        PlaylistRelink.plan(
                fixes.toList(),
                library.associateBy { it.path },
                library.associateBy { it.uid },
            ) {
                it.uid
            }
            .mapValues { (_, songs) -> songs.map { it.uid } }

    private fun fix(path: String, oldUid: String, vararg playlists: Pair<String, List<String>>) =
        PlaylistRelink.Fix(path, oldUid, playlists.toList())

    @Test
    fun editedSong_goesBackToItsPlace() {
        val library = listOf(Track("a", "1"), Track("B", "2"), Track("c", "3"))
        val order = listOf("c", "b", "a", "b")
        assertEquals(
            mapOf("p" to listOf("c", "B", "a", "B")),
            plan(library, fix("2", "b", "p" to order)),
        )
    }

    @Test
    fun batch_relinksEverySongInEveryPlaylist() {
        val library = listOf(Track("A", "1"), Track("B", "2"), Track("c", "3"))
        val p = "p" to listOf("a", "b", "c")
        val q = "q" to listOf("b", "c")
        assertEquals(
            mapOf("p" to listOf("A", "B", "c"), "q" to listOf("B", "c")),
            plan(library, fix("1", "a", p), fix("2", "b", p, q)),
        )
    }

    @Test
    fun sameUid_needsNothing() {
        val library = listOf(Track("a", "1"))
        assertEquals(
            emptyMap<String, List<String>>(),
            plan(library, fix("1", "a", "p" to listOf("a"))),
        )
    }

    @Test
    fun songInNoPlaylist_needsNothing() {
        assertEquals(
            emptyMap<String, List<String>>(),
            plan(listOf(Track("A", "1")), fix("1", "a")),
        )
    }

    @Test
    fun missingFile_doesNotTouchItsPlaylists() {
        val library = listOf(Track("b", "2"))
        assertEquals(
            emptyMap<String, List<String>>(),
            plan(library, fix("1", "a", "p" to listOf("a", "b"))),
        )
    }

    @Test
    fun otherSongsGoneFromTheLibrary_areLeftOut() {
        val library = listOf(Track("A", "1"))
        assertEquals(
            mapOf("p" to listOf("A")),
            plan(library, fix("1", "a", "p" to listOf("gone", "a"))),
        )
    }

    @Test
    fun songsThatSwappedUids_areFoundByPath() {
        val library = listOf(Track("b", "1"), Track("a", "2"))
        val p = "p" to listOf("a", "a", "b")
        assertEquals(
            mapOf("p" to listOf("b", "b", "a")),
            plan(library, fix("1", "a", p), fix("2", "b", p)),
        )
    }
}
