/*
 * Copyright (c) 2026 wdlctrl
 * HiddenSongs.kt is part of akoue, a fork of Auxio.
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
import androidx.compose.runtime.compositionLocalOf
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.oxycblt.auxio.music.resolve
import org.oxycblt.auxio.music.resolveNames
import org.oxycblt.auxio.stats.PlayStat
import org.oxycblt.musikr.Song
import timber.log.Timber as L

/**
 * Songs the user removed from the library. Matched by UID or by path, so a song stays hidden even
 * if its tags (and therefore its UID) change.
 */
@Singleton
class HiddenSongs @Inject constructor(@ApplicationContext private val context: Context) {
    data class Entry(val uid: String, val path: String, val title: String, val artist: String)

    private val prefs = context.getSharedPreferences("hidden_songs", Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<Entry>> = _entries

    fun isHidden(song: Song, entries: List<Entry> = _entries.value): Boolean =
        matcher(entries)(song)

    /**
     * A check against [entries] that builds the UID and path sets once, for running over a whole
     * library without scanning the list for every song.
     */
    fun matcher(entries: List<Entry> = _entries.value): (Song) -> Boolean =
        hiddenMatcher(entries, { it.uid.toString() }, { it.path.resolve(context) })

    fun hide(song: Song) {
        if (isHidden(song)) return
        val entry =
            Entry(
                song.uid.toString(),
                song.path.resolve(context),
                song.name.resolve(context),
                song.artists.resolveNames(context),
            )
        save(_entries.value + entry)
    }

    fun restore(entry: Entry) = save(_entries.value - entry)

    fun restoreAll() = save(emptyList())

    private fun save(list: List<Entry>) {
        val json = JSONArray()
        list.forEach {
            json.put(
                JSONObject()
                    .put("uid", it.uid)
                    .put("path", it.path)
                    .put("title", it.title)
                    .put("artist", it.artist),
            )
        }
        prefs.edit().putString(KEY, json.toString()).apply()
        _entries.value = list
    }

    private fun load(): List<Entry> =
        try {
            val json = JSONArray(prefs.getString(KEY, "[]"))
            (0 until json.length()).map {
                val o = json.getJSONObject(it)
                Entry(
                    o.getString("uid"),
                    o.getString("path"),
                    o.optString("title"),
                    o.optString("artist"),
                )
            }
        } catch (e: Exception) {
            L.e(e, "Unable to read hidden songs")
            emptyList()
        }

    private companion object {
        const val KEY = "entries"
    }
}

/** Checks if a song is in [entries] by its UID or its path. */
internal fun <T> hiddenMatcher(
    entries: List<HiddenSongs.Entry>,
    uid: (T) -> String,
    path: (T) -> String,
): (T) -> Boolean {
    if (entries.isEmpty()) return { false }
    val uids = entries.mapTo(HashSet()) { it.uid }
    val paths = entries.mapTo(HashSet()) { it.path }
    return { song -> uid(song) in uids || path(song) in paths }
}

/** Play counts of the visible library. */
val LocalPlays = compositionLocalOf<Map<Song, PlayStat>> { emptyMap() }

/** Songs currently hidden from the library, for filtering detail lists and counts. */
val LocalHidden = compositionLocalOf<Set<Song>> { emptySet() }

/** Drop hidden songs from [this], keeping order. */
fun Collection<Song>.visible(hidden: Set<Song>): List<Song> =
    if (hidden.isEmpty()) toList() else filterNot { it in hidden }
