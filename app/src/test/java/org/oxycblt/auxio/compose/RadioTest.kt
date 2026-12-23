/*
 * Copyright (c) 2026 wdlctrl
 * RadioTest.kt is part of akoue, a fork of Auxio.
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

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioTest {
    private data class Track(
        val id: Int,
        val artist: String?,
        val genre: String? = null,
        val year: Int? = null,
        val folder: String? = null,
    )

    private fun radio(seed: Track, library: List<Track>, size: Int = 50, random: Int = 1) =
        Radio.build(seed, library, size, Random(random)) {
            RadioFacts(
                listOfNotNull(it.artist),
                Radio.genreWords(listOfNotNull(it.genre)),
                it.year,
                it.folder,
            )
        }

    private val seed = Track(0, "a", "rock", 1995, "x")

    @Test
    fun startsWithSeed_andHasNoRepeats() {
        val library = listOf(seed) + (1..200).map { Track(it, "a${it % 30}", "rock") }
        val queue = radio(seed, library)
        assertEquals(seed, queue.first())
        assertEquals(51, queue.size)
        assertEquals(queue.size, queue.toSet().size)
    }

    @Test
    fun leavesOutOtherGenres_whenThereAreEnoughMatches() {
        val rock = (1..60).map { Track(it, "r$it", "rock", 1960) }
        val pop = (61..160).map { Track(it, "p$it", "pop", 1995, "x") }
        assertTrue(radio(seed, rock + pop).all { it.genre == "rock" })
    }

    @Test
    fun genresAreComparedByWord() {
        assertEquals(setOf("industrial", "metal"), Radio.genreWords(listOf("Industrial metal")))
        assertEquals(setOf("rb", "forro"), Radio.genreWords(listOf("R&B", "Forró")))
        assertEquals(emptySet<String>(), Radio.genreWords(listOf("Genre: ")))

        val same = (1..50).map { Track(it, "s$it", "hard rock") }
        val related = (51..100).map { Track(it, "r$it", "rock") }
        val other = (101..150).map { Track(it, "o$it", "pop") }
        val hard = seed.copy(genre = "hard rock")
        assertTrue(radio(hard, related + same + other).drop(1).all { it.genre == "hard rock" })
        assertTrue(radio(hard, related + other).drop(1).all { it.genre == "rock" })
    }

    @Test
    fun withoutGenre_goesByFolder() {
        val blank = Track(0, "a", folder = "x")
        val near = (1..20).map { Track(it, "n$it", "pop", folder = "x") }
        val far = (21..200).map { Track(it, "f$it", "pop", folder = "y") }
        assertEquals(near.toSet(), radio(blank, near + far).drop(1).toSet())
        // When everything is in one folder, it says nothing: only the short fill is left.
        assertEquals(16, radio(blank, near + far.map { it.copy(folder = "x") }).size)
    }

    @Test
    fun prefersCloseYears() {
        val near = (1..50).map { Track(it, "n$it", "rock", 1996) }
        val far = (51..100).map { Track(it, "f$it", "rock", 1950) }
        assertTrue(radio(seed, near + far).drop(1).all { it.year == 1996 })
    }

    @Test
    fun fewMatches_fillUpWithWeakOnes() {
        val rock = (1..3).map { Track(it, "r$it", "rock") }
        val sameYear = (4..100).map { Track(it, "p$it", "pop", 1995) }
        val queue = radio(seed, rock + sameYear)
        assertEquals(16, queue.size)
        assertTrue(queue.containsAll(rock))
    }

    @Test
    fun nothingSimilar_isJustTheSeed() {
        assertEquals(listOf(seed), radio(seed, listOf(seed, Track(1, "b", "pop", 1950, "y"))))
        // Two songs without any tags have nothing in common.
        val blank = Track(2, null)
        assertEquals(listOf(blank), radio(blank, listOf(blank, Track(3, null))))
    }

    @Test
    fun noArtistTakesOver_norPlaysTwiceInARow() {
        val own = (1..100).map { Track(it, "a", "rock", 1995, "x") }
        val others = (101..200).map { Track(it, "o${it % 10}", "rock") }
        for (random in 1..50) {
            val queue = radio(seed, own + others, random = random)
            assertEquals(10, queue.drop(1).count { it.artist == "a" })
            assertFalse(queue.zipWithNext().any { (a, b) -> a.artist == b.artist })
        }
    }

    @Test
    fun onlyOneArtist_stillPlays() {
        val own = (1..100).map { Track(it, "a", "rock") }
        assertEquals(16, radio(seed, own).size)
    }

    @Test
    fun changesFromOneTimeToTheNext() {
        val library = (1..200).map { Track(it, "a${it % 30}", "rock") }
        assertNotEquals(radio(seed, library, random = 1), radio(seed, library, random = 2))
    }
}
