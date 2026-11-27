/*
 * Copyright (c) 2026 wdlctrl
 * Formatting.kt is part of akoue, a fork of Auxio.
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

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.text.Normalizer
import java.text.NumberFormat
import java.util.Locale
import org.oxycblt.auxio.R
import org.oxycblt.auxio.music.resolve
import org.oxycblt.auxio.music.resolveNames
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Music
import org.oxycblt.musikr.Song
import org.oxycblt.musikr.fs.Format

/** mm:ss, or h:mm:ss for long items. Always zero padded ("04:11"). */
fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

fun formatCount(n: Int): String = NumberFormat.getIntegerInstance().format(n)

/** A counted noun from a plurals resource: "1 track", "1,234 tracks". */
fun Context.plural(@PluralsRes id: Int, n: Int): String =
    resources.getQuantityString(id, n, formatCount(n))

@Composable fun plural(@PluralsRes id: Int, n: Int): String = LocalContext.current.plural(id, n)

fun Format.shortName(): String =
    when (this) {
        is Format.MPEG3 -> "MP3"
        is Format.MPEG4 -> containing?.shortName() ?: "MP4"
        is Format.AAC -> "AAC"
        is Format.ALAC -> "ALAC"
        is Format.Ogg -> containing?.shortName() ?: "OGG"
        is Format.Opus -> "OPUS"
        is Format.Vorbis -> "VORBIS"
        is Format.FLAC -> "FLAC"
        is Format.Wav -> "WAV"
        is Format.Unknown -> extension ?: "?"
    }

val Format.isLossless: Boolean
    get() =
        when (this) {
            is Format.FLAC,
            is Format.ALAC,
            is Format.Wav -> true
            is Format.MPEG4 -> containing?.isLossless == true
            is Format.Ogg -> containing?.isLossless == true
            else -> false
        }

private fun sampleRate(hz: Int): String? {
    if (hz <= 0) return null
    val khz = hz / 1000.0
    return if (hz % 1000 == 0) "${hz / 1000}kHz" else "%.1fkHz".format(Locale.US, khz)
}

/** "FLAC • 96kHz • 2304kbps" — the technical badge shown in the now playing screen. */
fun Song.techBadge(): String =
    listOfNotNull(
            format.shortName(),
            sampleRate(sampleRateHz),
            bitrateKbps.takeIf { it > 0 }?.let { "${it}kbps" },
        )
        .joinToString(" • ")

/** "FLAC • 96kHz" or "MP3 • 320kbps" — the compact variant used by rows and the mini player. */
fun Song.techShort(): String =
    if (format.isLossless) {
        listOfNotNull(format.shortName(), sampleRate(sampleRateHz)).joinToString(" • ")
    } else {
        listOfNotNull(format.shortName(), bitrateKbps.takeIf { it > 0 }?.let { "${it}kbps" })
            .joinToString(" • ")
    }

fun Music.label(context: Context) = name.resolve(context)

fun Song.artistLabel(context: Context) = artists.resolveNames(context)

/** "Title — Artist", used as the subtitle of drawers about one song. */
fun Song.fullLabel(context: Context) = "${label(context)} — ${artistLabel(context)}"

fun Album.artistLabel(context: Context) = artists.resolveNames(context)

fun Album.yearLabel(context: Context): String? = dates?.resolve(context)

fun Artist.summary(context: Context, hidden: Set<Song> = emptySet()): String {
    val albums = explicitAlbums.count { a -> a.songs.any { it !in hidden } }
    val songCount = songs.count { it !in hidden }
    return buildString {
        if (albums > 0) append(context.plural(R.plurals.ak_albums, albums)).append(" • ")
        append(context.plural(R.plurals.ak_tracks, songCount))
    }
}

/**
 * Typographic "code" used by the generated artwork when a song has no embedded cover. Example:
 * Radiohead track 1 -> "RH—01".
 */
fun codeFor(name: String, number: Int?): String {
    val words = name.split(' ', '-', '_', '.').filter { it.isNotBlank() && it[0].isLetterOrDigit() }
    val initials =
        when {
            words.size >= 2 -> "${words[0][0]}${words[1][0]}"
            words.size == 1 -> words[0].take(2)
            else -> "??"
        }.uppercase()
    return "$initials—%02d".format(number ?: 0)
}

private val DIACRITICS = Regex("\\p{Mn}+")

/** Lowercase without accents ("Construção" -> "construcao"), for search and file names. */
fun String.foldAccents(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(DIACRITICS, "")
