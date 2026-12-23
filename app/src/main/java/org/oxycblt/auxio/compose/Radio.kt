/*
 * Copyright (c) 2026 wdlctrl
 * Radio.kt is part of akoue, a fork of Auxio.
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

/**
 * What the radio compares between songs. Values only need to be equal when they mean the same thing
 * (UIDs, for instance), and unknown artists or genres are left out. Kept free of Android and musikr
 * types so the choice can be unit tested.
 */
data class RadioFacts(
    /** Track artists first, then the album's. The first one is the "main" artist. */
    val artists: List<Any>,
    /** From [Radio.genreWords]. */
    val genres: Set<String>,
    val year: Int?,
    val folder: Any?,
)

/**
 * Builds a queue of songs similar to one song, from local tags alone.
 *
 * Sharing a genre word or an artist makes a song a real match. A close year and the same folder
 * only order those, and fill the queue up when there are too few of them. A song without a genre
 * goes by its folder instead, unless that is where most of the library is.
 */
object Radio {
    const val SIZE = 50

    /** Weak matches are used only up to this many songs. */
    private const val MIN_SIZE = 15

    private const val GENRE = 4.0
    private const val ARTIST = 3.0
    private const val YEAR_NEAR = 2.0
    private const val YEAR_DECADE = 1.0
    private const val FOLDER = 1.0
    /** Random extra, so that two radios from the same song are not the same. */
    private const val JITTER = 1.5

    private val WORD_GAP = Regex("[^\\p{L}\\p{N}]+")
    /** Words that say nothing about the genre, including the label some taggers leave behind. */
    private val NOISE = setOf("genre", "music", "other", "unknown", "and", "the", "of", "e", "et")

    /** "Industrial Metal" is close to "Metal", so genres are compared by their words. */
    fun genreWords(genres: List<String>): Set<String> =
        genres
            .flatMap { FilterQuery.normalize(it).replace("&", "").split(WORD_GAP) }
            .filterTo(HashSet()) { it.isNotEmpty() && it !in NOISE }

    private class Scored<T>(val item: T, val artist: Any?, val strong: Boolean, val score: Double)

    /**
     * @param library Where to pick from; [seed] itself is skipped.
     * @return [seed] followed by the picked songs, or just [seed] when nothing is similar.
     */
    fun <T> build(
        seed: T,
        library: Collection<T>,
        size: Int = SIZE,
        random: Random = Random,
        facts: (T) -> RadioFacts,
    ): List<T> {
        val from = facts(seed)
        val others = library.filter { it != seed }.map { it to facts(it) }
        val neighbors = others.count { (_, song) -> song.folder == from.folder }
        val byFolder = from.genres.isEmpty() && neighbors <= others.size / 4
        val ranked =
            others
                .asSequence()
                .mapNotNull { (item, song) -> score(item, from, song, byFolder, random) }
                .sortedByDescending { it.score }
                .toList()
        val (strong, weak) = ranked.partition { it.strong }

        // No artist gets more than a fifth of the queue, unless there is not much else.
        val perArtist = (size / 5).coerceAtLeast(1)
        val taken = HashMap<Any, Int>()
        val picked = mutableListOf<Scored<T>>()
        val leftOver = mutableListOf<Scored<T>>()
        for (song in strong) {
            if (picked.size == size) break
            val count = song.artist?.let { taken[it] } ?: 0
            if (count >= perArtist) {
                leftOver.add(song)
            } else {
                picked.add(song)
                song.artist?.let { taken[it] = count + 1 }
            }
        }
        val missing = minOf(MIN_SIZE, size) - picked.size
        if (missing > 0) picked.addAll((leftOver + weak).take(missing))

        return listOf(seed) + spread(picked.shuffled(random), from.artists.firstOrNull())
    }

    private fun <T> score(
        item: T,
        from: RadioFacts,
        song: RadioFacts,
        byFolder: Boolean,
        random: Random,
    ): Scored<T>? {
        val shared = song.genres.count { it in from.genres }
        val folder = from.folder != null && from.folder == song.folder
        val artist = song.artists.any { it in from.artists }
        var score = 0.0
        // The same genre scores in full, one that only shares a word less.
        if (shared > 0) score += GENRE * shared / (from.genres.size + song.genres.size - shared)
        if (artist) score += ARTIST
        if (from.year != null && song.year != null) {
            val apart = kotlin.math.abs(from.year - song.year)
            if (apart <= 3) score += YEAR_NEAR else if (apart <= 10) score += YEAR_DECADE
        }
        if (folder) score += if (byFolder) GENRE else FOLDER
        if (score == 0.0) return null
        return Scored(
            item,
            song.artists.firstOrNull(),
            shared > 0 || artist || (folder && byFolder),
            score + random.nextDouble(JITTER),
        )
    }

    /** Keeps the order of [songs], but avoids the same main artist twice in a row. */
    private fun <T> spread(songs: List<Scored<T>>, before: Any?): List<T> {
        val rest = songs.toMutableList()
        val left = HashMap<Any, Int>()
        songs.forEach { song -> song.artist?.let { left[it] = (left[it] ?: 0) + 1 } }
        val result = ArrayList<T>(songs.size)
        var last = before
        while (rest.isNotEmpty()) {
            // An artist with more than half of what is left has to go now, or would pile up.
            val crowded =
                left.entries.firstOrNull { it.value * 2 > rest.size && it.key != last }?.key
            var next = rest.indexOfFirst {
                if (crowded != null) it.artist == crowded
                else it.artist == null || it.artist != last
            }
            if (next < 0) next = 0
            val song = rest.removeAt(next)
            song.artist?.let { left[it] = left.getValue(it) - 1 }
            result.add(song.item)
            last = song.artist
        }
        return result
    }
}
