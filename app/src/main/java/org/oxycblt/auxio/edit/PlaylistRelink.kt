/*
 * Copyright (c) 2026 wdlctrl
 * PlaylistRelink.kt is part of akoue, a fork of Auxio.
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

/**
 * Works out how playlists get edited songs back. Playlists store songs by UID and editing tags
 * changes the UID, so an edited song is found again by its path.
 */
internal object PlaylistRelink {
    /**
     * An edited file.
     *
     * @param playlists Every playlist that had the song, with its full song order before the edit.
     */
    class Fix<U>(val path: String, val oldUid: U, val playlists: List<Pair<U, List<U>>>)

    /**
     * The playlists to rewrite, each with its new songs in the original order. Songs that are not
     * in the library anymore are left out. Edits that kept the UID need nothing.
     */
    fun <U, S> plan(
        fixes: List<Fix<U>>,
        byPath: Map<String, S>,
        byUid: Map<U, S>,
        uidOf: (S) -> U,
    ): Map<U, List<S>> {
        val orders = LinkedHashMap<U, List<U>>()
        val replacements = HashMap<U, S>()
        for (fix in fixes) {
            val edited = byPath[fix.path] ?: continue
            if (uidOf(edited) == fix.oldUid) continue
            replacements[fix.oldUid] = edited
            for ((playlist, order) in fix.playlists) orders.getOrPut(playlist) { order }
        }
        return orders.mapValues { (_, order) ->
            order.mapNotNull { uid -> replacements[uid] ?: byUid[uid] }
        }
    }
}
