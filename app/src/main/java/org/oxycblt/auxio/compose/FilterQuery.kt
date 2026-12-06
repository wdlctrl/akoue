/*
 * Copyright (c) 2026 wdlctrl
 * FilterQuery.kt is part of akoue, a fork of Auxio.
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

import java.text.Normalizer

/**
 * What the console filter knows about one song. Text fields are already lowercase and without
 * accents. Kept free of Android and musikr types so the query language can be unit tested.
 */
data class SongFacts(
    /** Title, artists, album, format and folder name together, for plain words. */
    val text: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val path: String,
    /** Short format name and file extension, e.g. "flac", or "aac m4a". */
    val ext: String,
    val kbps: Int,
    val khz: Double,
    val year: Int?,
    val durationMs: Long,
    val addedMs: Long,
    val lossless: Boolean,
)

/** What the play statistics say about one song. */
data class PlayFacts(
    val plays: Int = 0,
    /** When the song last counted as played, or null if it never did. */
    val lastPlayedMs: Long? = null,
)

/**
 * The console filter query. Plain words match anywhere; `key:value` terms filter one field:
 * `ext:flac`, `kbps:>300`, `khz:>=96`, `year:2010..2020`, `dur:<3m`, `path:rock`, `artist:`,
 * `album:`, `genre:`, `title:`, `plays:0`, `added:<30d`, `last:>180d`, `is:lossless`.
 *
 * A leading `-` negates a term, commas mean "any of" (`ext:flac,alac`) and quotes keep spaces
 * (`artist:"pink floyd"`). Every term must match. A term with an unknown key or a value that
 * doesn't parse is treated as a plain word, so a typo never empties the list.
 */
class FilterQuery private constructor(val terms: List<Term>) {
    val isEmpty: Boolean
        get() = terms.isEmpty()

    /** True when the query has at least one `key:value` term. */
    val hasOperators: Boolean
        get() = terms.any { it.condition !is Condition.Text }

    fun matches(song: SongFacts, play: PlayFacts, nowMs: Long): Boolean = terms.all {
        it.negated != it.condition.matches(song, play, nowMs)
    }

    class Term(val condition: Condition, val negated: Boolean)

    sealed interface Condition {
        fun matches(song: SongFacts, play: PlayFacts, nowMs: Long): Boolean

        data class Text(val word: String) : Condition {
            override fun matches(song: SongFacts, play: PlayFacts, nowMs: Long) =
                song.text.contains(word)
        }

        data class Field(val field: TextField, val anyOf: List<String>) : Condition {
            override fun matches(song: SongFacts, play: PlayFacts, nowMs: Long): Boolean {
                val value = field.of(song)
                return anyOf.any { word ->
                    if (field == TextField.EXT) value.split(' ').contains(word)
                    else value.contains(word)
                }
            }
        }

        data class Number(val field: NumberField, val range: ClosedFloatingPointRange<Double>) :
            Condition {
            override fun matches(song: SongFacts, play: PlayFacts, nowMs: Long): Boolean {
                val value = field.of(song, play, nowMs) ?: return false
                return value in range
            }
        }

        data class Flag(val flag: FlagKind) : Condition {
            override fun matches(song: SongFacts, play: PlayFacts, nowMs: Long) =
                when (flag) {
                    FlagKind.LOSSLESS -> song.lossless
                    FlagKind.LOSSY -> !song.lossless
                    FlagKind.PLAYED -> play.plays > 0
                    FlagKind.UNPLAYED -> play.plays == 0
                }
        }
    }

    enum class TextField(val of: (SongFacts) -> String) {
        EXT({ it.ext }),
        PATH({ it.path }),
        ARTIST({ it.artist }),
        ALBUM({ it.album }),
        GENRE({ it.genre }),
        TITLE({ it.title }),
    }

    enum class NumberField(val unit: ValueUnit, val of: (SongFacts, PlayFacts, Long) -> Double?) {
        KBPS(ValueUnit.PLAIN, { s, _, _ -> s.kbps.takeIf { it > 0 }?.toDouble() }),
        KHZ(ValueUnit.KHZ, { s, _, _ -> s.khz.takeIf { it > 0 } }),
        YEAR(ValueUnit.PLAIN, { s, _, _ -> s.year?.toDouble() }),
        DUR(ValueUnit.DURATION, { s, _, _ -> s.durationMs.takeIf { it > 0 }?.div(1000.0) }),
        PLAYS(ValueUnit.PLAIN, { _, p, _ -> p.plays.toDouble() }),
        /** Age in seconds, so `added:<30d` means "added in the last 30 days". */
        ADDED(
            ValueUnit.AGE,
            { s, _, now ->
                s.addedMs.takeIf { it > 0 }?.let { (now - it).coerceAtLeast(0) / 1000.0 }
            },
        ),
        /**
         * Seconds since the song last played, so `last:>180d` means "not played in six months". A
         * song that never played counts as played infinitely long ago.
         */
        LAST(
            ValueUnit.AGE,
            { _, p, now ->
                p.lastPlayedMs?.let { (now - it).coerceAtLeast(0) / 1000.0 }
                    ?: Double.POSITIVE_INFINITY
            },
        ),
    }

    enum class ValueUnit {
        PLAIN,
        KHZ,
        /** Seconds; "3m", "1m30s", "90s", "3:30". A bare number is minutes. */
        DURATION,
        /** Seconds; "30d", "2w", "6mo", "1y", "12h". A bare number is days. */
        AGE,
    }

    enum class FlagKind {
        LOSSLESS,
        LOSSY,
        PLAYED,
        UNPLAYED,
    }

    companion object {
        /** Operator names, including Portuguese aliases. Keys are accent-free. */
        private val TEXT_KEYS =
            mapOf(
                "ext" to TextField.EXT,
                "format" to TextField.EXT,
                "formato" to TextField.EXT,
                "path" to TextField.PATH,
                "folder" to TextField.PATH,
                "pasta" to TextField.PATH,
                "artist" to TextField.ARTIST,
                "artista" to TextField.ARTIST,
                "album" to TextField.ALBUM,
                "genre" to TextField.GENRE,
                "genero" to TextField.GENRE,
                "title" to TextField.TITLE,
                "titulo" to TextField.TITLE,
            )

        private val NUMBER_KEYS =
            mapOf(
                "kbps" to NumberField.KBPS,
                "bitrate" to NumberField.KBPS,
                "khz" to NumberField.KHZ,
                "year" to NumberField.YEAR,
                "ano" to NumberField.YEAR,
                "dur" to NumberField.DUR,
                "duracao" to NumberField.DUR,
                "plays" to NumberField.PLAYS,
                "added" to NumberField.ADDED,
                "last" to NumberField.LAST,
            )

        private val FLAGS =
            mapOf(
                "lossless" to FlagKind.LOSSLESS,
                "lossy" to FlagKind.LOSSY,
                "played" to FlagKind.PLAYED,
                "unplayed" to FlagKind.UNPLAYED,
            )

        /** The operators shown as chips in the console help, in display order. */
        val SUGGESTIONS =
            listOf(
                "ext:",
                "kbps:",
                "khz:",
                "year:",
                "dur:",
                "path:",
                "artist:",
                "album:",
                "genre:",
                "plays:",
                "added:",
                "last:",
                "is:",
            )

        private val DIACRITICS = Regex("\\p{Mn}+")

        fun normalize(s: String): String =
            Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(DIACRITICS, "")

        fun parse(raw: String): FilterQuery =
            FilterQuery(tokenize(raw).mapNotNull { parseToken(it) })

        /** Splits on spaces, keeping "quoted parts" together (and dropping the quotes). */
        internal fun tokenize(raw: String): List<String> {
            val tokens = mutableListOf<String>()
            val current = StringBuilder()
            var quoted = false
            for (c in raw) {
                when {
                    c == '"' -> quoted = !quoted
                    c.isWhitespace() && !quoted -> {
                        if (current.isNotEmpty()) tokens.add(current.toString())
                        current.clear()
                    }
                    else -> current.append(c)
                }
            }
            if (current.isNotEmpty()) tokens.add(current.toString())
            return tokens
        }

        private fun parseToken(token: String): Term? {
            val negated = token.length > 1 && token.startsWith('-')
            val body = normalize(if (negated) token.substring(1) else token)
            // "?" opens the help in the UI; it isn't a search term.
            if (body.isEmpty() || body == "?") return null
            val condition = parseCondition(body) ?: Condition.Text(body)
            return Term(condition, negated)
        }

        private fun parseCondition(body: String): Condition? {
            val colon = body.indexOf(':')
            if (colon <= 0 || colon == body.lastIndex) return null
            val key = body.substring(0, colon)
            val value = body.substring(colon + 1)

            TEXT_KEYS[key]?.let { field ->
                val words = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                return if (words.isEmpty()) null else Condition.Field(field, words)
            }
            NUMBER_KEYS[key]?.let { field ->
                return parseRange(value, field.unit)?.let { Condition.Number(field, it) }
            }
            if (key == "is") return FLAGS[value]?.let { Condition.Flag(it) }
            return null
        }

        /** "300", ">300", ">=96", "<3m", "2010..2020", "2010..", "..2020". */
        internal fun parseRange(value: String, unit: ValueUnit): ClosedFloatingPointRange<Double>? {
            val dots = value.indexOf("..")
            if (dots >= 0) {
                val lo = value.substring(0, dots)
                val hi = value.substring(dots + 2)
                if (lo.isEmpty() && hi.isEmpty()) return null
                val min = if (lo.isEmpty()) Double.NEGATIVE_INFINITY else parseValue(lo, unit)
                val max = if (hi.isEmpty()) Double.POSITIVE_INFINITY else parseValue(hi, unit)
                if (min == null || max == null || min > max) return null
                return min..max
            }
            val op = listOf(">=", "<=", ">", "<", "=").firstOrNull { value.startsWith(it) } ?: ""
            val number = parseValue(value.substring(op.length), unit) ?: return null
            // Strict comparisons on doubles: nudge by a tiny step. Every unit is >= 1e-3 apart.
            val step = 1e-6
            return when (op) {
                ">=" -> number..Double.POSITIVE_INFINITY
                "<=" -> Double.NEGATIVE_INFINITY..number
                ">" -> (number + step)..Double.POSITIVE_INFINITY
                "<" -> Double.NEGATIVE_INFINITY..(number - step)
                else -> exact(number, unit)
            }
        }

        /** "dur:3m" means 3:00 to 3:59, "khz:44" means 44.0 to 44.9; plain numbers are exact. */
        private fun exact(number: Double, unit: ValueUnit): ClosedFloatingPointRange<Double> =
            when (unit) {
                ValueUnit.DURATION -> number..(number + 59.999)
                ValueUnit.KHZ -> number..(number + 0.999)
                ValueUnit.AGE -> number..(number + 86_399.999)
                ValueUnit.PLAIN -> number..number
            }

        private val DURATION_PART = Regex("(\\d+(?:\\.\\d+)?)(h|m|s)")
        private val AGE = Regex("(\\d+(?:\\.\\d+)?)(mo|h|d|w|y)?")

        internal fun parseValue(text: String, unit: ValueUnit): Double? {
            val t = text.trim()
            if (t.isEmpty()) return null
            return when (unit) {
                ValueUnit.PLAIN -> t.removeSuffix("k").toDoubleOrNull()
                ValueUnit.KHZ -> {
                    val n = t.removeSuffix("khz").removeSuffix("k").toDoubleOrNull() ?: return null
                    // Accept hertz too: khz:96000 == khz:96.
                    if (n >= 1000) n / 1000 else n
                }
                ValueUnit.DURATION -> parseDuration(t)
                ValueUnit.AGE -> {
                    val m = AGE.matchEntire(t) ?: return null
                    val n = m.groupValues[1].toDouble()
                    val seconds =
                        when (m.groupValues[2]) {
                            "h" -> 3600.0
                            "w" -> 7 * 86400.0
                            "mo" -> 30 * 86400.0
                            "y" -> 365 * 86400.0
                            else -> 86400.0
                        }
                    n * seconds
                }
            }
        }

        private fun parseDuration(t: String): Double? {
            if (':' in t) {
                val parts = t.split(':').map { it.toIntOrNull() ?: return null }
                if (parts.size > 3 || parts.drop(1).any { it >= 60 }) return null
                return parts.fold(0.0) { acc, p -> acc * 60 + p }
            }
            t.toDoubleOrNull()?.let {
                return it * 60
            }
            var rest = t
            var total = 0.0
            while (rest.isNotEmpty()) {
                val m = DURATION_PART.find(rest) ?: return null
                if (m.range.first != 0) return null
                val n = m.groupValues[1].toDouble()
                total +=
                    when (m.groupValues[2]) {
                        "h" -> n * 3600
                        "m" -> n * 60
                        else -> n
                    }
                rest = rest.substring(m.range.last + 1)
            }
            return total
        }
    }
}
