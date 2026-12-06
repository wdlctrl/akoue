/*
 * Copyright (c) 2026 wdlctrl
 * FilterQueryTest.kt is part of akoue, a fork of Auxio.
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

class FilterQueryTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private val flac =
        SongFacts(
            text = "wish you were here pink floyd wish you were here flac rock",
            title = "wish you were here",
            artist = "pink floyd",
            album = "wish you were here",
            genre = "progressive rock",
            path = "/storage/music/rock/pink floyd",
            ext = "flac",
            kbps = 1024,
            khz = 96.0,
            year = 1975,
            durationMs = 334_000,
            addedMs = now - 3 * day,
            lossless = true,
        )

    private val mp3 =
        SongFacts(
            text = "construcao chico buarque construcao mp3 mpb",
            title = "construcao",
            artist = "chico buarque",
            album = "construcao",
            genre = "mpb",
            path = "/storage/music/mpb",
            ext = "mp3",
            kbps = 192,
            khz = 44.1,
            year = 1971,
            durationMs = 384_000,
            addedMs = now - 400 * day,
            lossless = false,
        )

    private val bare =
        mp3.copy(text = "untitled", title = "untitled", kbps = 0, khz = 0.0, year = null)

    private fun FilterQuery.hits(song: SongFacts, plays: Int = 0, lastPlayedMs: Long? = null) =
        matches(song, PlayFacts(plays, lastPlayedMs), now)

    private fun q(text: String) = FilterQuery.parse(text)

    @Test
    fun plainWordsMatchAnywhereAndAllMustMatch() {
        assertTrue(q("pink").hits(flac))
        assertTrue(q("pink rock").hits(flac))
        assertFalse(q("pink mpb").hits(flac))
        assertFalse(q("pink").hasOperators)
    }

    @Test
    fun accentsAndCaseAreIgnored() {
        assertTrue(q("CONSTRUÇÃO").hits(mp3))
        assertTrue(q("artista:\"Chico Buarque\"").hits(mp3))
    }

    @Test
    fun ext() {
        assertTrue(q("ext:flac").hits(flac))
        assertFalse(q("ext:flac").hits(mp3))
        assertTrue(q("ext:flac,mp3").hits(mp3))
        assertTrue(q("-ext:mp3").hits(flac))
        assertFalse(q("-ext:mp3").hits(mp3))
        assertFalse(q("ext:fl").hits(flac))
        assertTrue(q("ext:flac").hasOperators)
    }

    @Test
    fun numberComparisons() {
        assertTrue(q("kbps:>300").hits(flac))
        assertFalse(q("kbps:>300").hits(mp3))
        assertTrue(q("kbps:<=192").hits(mp3))
        assertTrue(q("kbps:192").hits(mp3))
        assertFalse(q("kbps:>192").hits(mp3))
        assertTrue(q("khz:>=96").hits(flac))
        assertTrue(q("khz:44.1").hits(mp3))
        assertTrue(q("khz:96000").hits(flac))
    }

    @Test
    fun yearRanges() {
        assertTrue(q("year:1970..1979").hits(flac))
        assertTrue(q("year:1975").hits(flac))
        assertFalse(q("year:1976..").hits(flac))
        assertTrue(q("year:..1972").hits(mp3))
        assertTrue(q("ano:1971").hits(mp3))
    }

    @Test
    fun durations() {
        assertTrue(q("dur:<6m").hits(flac))
        assertFalse(q("dur:<6m").hits(mp3))
        assertTrue(q("dur:>5m30s").hits(flac))
        assertTrue(q("dur:5:34").hits(flac))
        assertTrue(q("dur:5m").hits(flac))
        assertTrue(q("dur:5").hits(flac))
        assertFalse(q("dur:4").hits(flac))
    }

    @Test
    fun playsAndFlags() {
        assertTrue(q("plays:0").hits(flac, plays = 0))
        assertFalse(q("plays:0").hits(flac, plays = 2))
        assertTrue(q("plays:>1").hits(flac, plays = 2))
        assertTrue(q("is:unplayed").hits(flac, plays = 0))
        assertTrue(q("is:played").hits(flac, plays = 1))
        assertTrue(q("is:lossless").hits(flac))
        assertTrue(q("is:lossy").hits(mp3))
        assertTrue(q("-is:lossless").hits(mp3))
    }

    @Test
    fun addedAge() {
        assertTrue(q("added:<30d").hits(flac))
        assertFalse(q("added:<30d").hits(mp3))
        assertTrue(q("added:>1y").hits(mp3))
        assertTrue(q("added:<1w").hits(flac))
        assertTrue(q("added:<2mo").hits(flac))
    }

    @Test
    fun lastPlayed() {
        val recent = now - 2 * day
        val old = now - 400 * day
        assertTrue(q("last:>180d").hits(flac, plays = 3, lastPlayedMs = old))
        assertFalse(q("last:>180d").hits(flac, plays = 3, lastPlayedMs = recent))
        // Never played counts as played infinitely long ago.
        assertTrue(q("last:>180d").hits(flac))
        assertTrue(q("last:>1y").hits(flac))
        assertFalse(q("last:<1w").hits(flac))
        assertTrue(q("last:<1w").hits(flac, plays = 1, lastPlayedMs = recent))
        assertFalse(q("last:2d").hits(flac))
        assertTrue(q("-last:>180d").hits(flac, plays = 1, lastPlayedMs = recent))
        assertFalse(q("-last:>180d").hits(flac))
    }

    @Test
    fun textFields() {
        assertTrue(q("path:rock").hits(flac))
        assertFalse(q("path:rock").hits(mp3))
        assertTrue(q("pasta:mpb").hits(mp3))
        assertTrue(q("genre:rock").hits(flac))
        assertTrue(q("gênero:mpb").hits(mp3))
        assertTrue(q("album:here artist:floyd").hits(flac))
    }

    @Test
    fun missingValuesNeverMatchButMatchWhenNegated() {
        assertFalse(q("kbps:>0").hits(bare))
        assertFalse(q("year:1900..2100").hits(bare))
        assertTrue(q("-year:1900..2100").hits(bare))
    }

    @Test
    fun invalidOperatorsFallBackToText() {
        assertFalse(q("year:abc").hasOperators)
        assertFalse(q("foo:bar").hasOperators)
        assertFalse(q("is:whatever").hasOperators)
        assertFalse(q("kbps:").hasOperators)
        assertFalse(q("year:2020..2010").hasOperators)
        assertTrue(q("re:zero").terms.single().condition is FilterQuery.Condition.Text)
    }

    @Test
    fun mixedQuery() {
        val query = q("pink year:<1980 is:lossless -ext:mp3")
        assertTrue(query.hits(flac))
        assertFalse(query.hits(mp3))
        assertEquals(4, query.terms.size)
    }

    @Test
    fun lonelyDashIsIgnoredAsNegation() {
        assertEquals(1, q("-").terms.size)
        assertTrue(q("").isEmpty)
        assertTrue(q("?").isEmpty)
    }
}
