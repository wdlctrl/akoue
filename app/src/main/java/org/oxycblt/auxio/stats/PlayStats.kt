/*
 * Copyright (c) 2026 wdlctrl
 * PlayStats.kt is part of akoue, a fork of Auxio.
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

package org.oxycblt.auxio.stats

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.oxycblt.musikr.Song
import timber.log.Timber as L

/** Play counts, readable as a flow by the UI and written by [PlayTracker]. */
@Singleton
class PlayStats
@Inject
constructor(@ApplicationContext private val context: Context, private val dao: PlayStatDao) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _all = MutableStateFlow<List<PlayStat>>(emptyList())
    val all: StateFlow<List<PlayStat>> = _all

    init {
        scope.launch { dao.all().collect { _all.value = it } }
    }

    fun recordPlay(song: Song) {
        val uid = song.uid.toString()
        val path = song.path.resolve(context)
        L.d("Counting a play of $uid")
        scope.launch { dao.recordPlay(uid, path, System.currentTimeMillis()) }
    }

    /** Match the stored stats against [songs]: by UID first, then by path. */
    fun resolve(songs: List<Song>, stats: List<PlayStat>): Map<Song, PlayStat> {
        if (stats.isEmpty()) return emptyMap()
        val byUid = songs.associateBy { it.uid.toString() }
        val result = HashMap<Song, PlayStat>(stats.size)
        val unmatched = ArrayList<PlayStat>()
        for (stat in stats) {
            val song = byUid[stat.uid]
            if (song != null) result[song] = stat else unmatched.add(stat)
        }
        if (unmatched.isNotEmpty()) {
            val byPath = songs.associateBy { it.path.resolve(context) }
            for (stat in unmatched) {
                val song = byPath[stat.path] ?: continue
                if (song !in result) result[song] = stat
            }
        }
        return result
    }
}
