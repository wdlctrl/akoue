/*
 * Copyright (c) 2026 wdlctrl
 * AppState.kt is part of akoue, a fork of Auxio.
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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Genre
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song

/** Screens stacked on top of the panorama home. */
sealed interface Route {
    data class AlbumDetail(val album: Album) : Route

    data class ArtistDetail(val artist: Artist) : Route

    data class PlaylistDetail(val playlist: Playlist) : Route

    data class GenreDetail(val genre: Genre) : Route

    data class FolderDetail(val folderKey: String) : Route

    data object Settings : Route

    data class EditTags(val song: Song) : Route
}

/** What the playlist drawer is currently acting on. */
sealed interface DrawerTarget {
    data class Songs(val songs: List<Song>, val subtitle: String) : DrawerTarget

    /** Opened from "+ nova playlist": just create an empty one. */
    data object NewOnly : DrawerTarget
}

/** Long-press actions on a playlist card. */
data class PlaylistMenu(val playlist: Playlist)

/** Pending "remove [song] from [playlist]" waiting for the user's confirmation. */
data class RemoveRequest(val playlist: Playlist, val song: Song)

/** Plain UI state shared by every screen. Backend state lives in the ViewModels. */
@Stable
class AppState {
    val backStack = mutableStateListOf<Route>()
    val route: Route?
        get() = backStack.lastOrNull()

    var nowPlayingOpen by mutableStateOf(false)
    var queueOpen by mutableStateOf(false)
    var drawer by mutableStateOf<DrawerTarget?>(null)
    var playlistMenu by mutableStateOf<PlaylistMenu?>(null)
    var removeRequest by mutableStateOf<RemoveRequest?>(null)
    var songMenu by mutableStateOf<SongMenu?>(null)

    var batchMode by mutableStateOf(false)
        private set

    /** Tracks tab ordered by play count instead of the library sort. */
    var sortByPlays by mutableStateOf(false)

    val selected = mutableStateListOf<Song>()

    var toast by mutableStateOf<Toast?>(null)
        private set

    private var toastSeq = 0L

    /** Direction of the last navigation, used by the screen transition. */
    var forward by mutableStateOf(true)
        private set

    fun push(route: Route) {
        forward = true
        nowPlayingOpen = false
        queueOpen = false
        backStack.add(route)
    }

    fun pop(): Boolean {
        if (backStack.isEmpty()) return false
        forward = false
        backStack.removeAt(backStack.lastIndex)
        return true
    }

    /** Enter batch mode with [song] already selected. */
    fun startBatchWith(song: Song) {
        batchMode = true
        selected.clear()
        selected.add(song)
    }

    fun toggleBatch() {
        batchMode = !batchMode
        selected.clear()
    }

    fun exitBatch() {
        batchMode = false
        selected.clear()
    }

    fun toggleSelected(song: Song) {
        if (selected.contains(song)) selected.remove(song) else selected.add(song)
    }

    fun showToast(message: String, action: String? = null, onAction: (() -> Unit)? = null) {
        toast = Toast(message, ++toastSeq, action, onAction)
    }

    fun openDrawerFor(song: Song, subtitle: String) {
        drawer = DrawerTarget.Songs(listOf(song), subtitle)
    }

    fun openDrawerFor(songs: List<Song>, subtitle: String) {
        if (songs.isEmpty()) return
        drawer = DrawerTarget.Songs(songs, subtitle)
    }

    /** True when [back] has something to close; keep in sync with its branches. */
    val canGoBack: Boolean
        get() =
            songMenu != null ||
                removeRequest != null ||
                playlistMenu != null ||
                drawer != null ||
                queueOpen ||
                nowPlayingOpen ||
                batchMode ||
                backStack.isNotEmpty()

    /** Handle system back. Returns false if nothing consumed it. */
    fun back(): Boolean =
        when {
            songMenu != null -> {
                songMenu = null
                true
            }
            removeRequest != null -> {
                removeRequest = null
                true
            }
            playlistMenu != null -> {
                playlistMenu = null
                true
            }
            drawer != null -> {
                drawer = null
                true
            }
            queueOpen -> {
                queueOpen = false
                true
            }
            nowPlayingOpen -> {
                nowPlayingOpen = false
                true
            }
            batchMode -> {
                exitBatch()
                true
            }
            else -> pop()
        }
}

data class Toast(
    val message: String,
    val id: Long,
    val action: String? = null,
    val onAction: (() -> Unit)? = null,
)

val LocalAppState = staticCompositionLocalOf<AppState> { error("No AppState") }

@Composable fun rememberAppState() = remember { AppState() }
