/*
 * Copyright (c) 2026 wdlctrl
 * LibraryViewModel.kt is part of akoue, a fork of Auxio.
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.oxycblt.auxio.list.ListSettings
import org.oxycblt.auxio.music.MusicRepository
import org.oxycblt.auxio.music.resolve
import org.oxycblt.auxio.music.resolveNames
import org.oxycblt.auxio.stats.PlayStat
import org.oxycblt.auxio.stats.PlayStats
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Genre
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song
import timber.log.Timber as L

/** A directory that directly contains at least one song. */
data class Folder(val name: String, val fullPath: String, val songs: List<Song>) {
    val key: String
        get() = fullPath
}

/** A fully sorted, UI-ready snapshot of the library. */
data class LibrarySnapshot(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val genres: List<Genre> = emptyList(),
    val searchKeys: Map<Song, String> = emptyMap(),
    /** Songs removed from the library by the user (still on disk). */
    val hidden: Set<Song> = emptySet(),
) {
    val totalSongs: Int
        get() = songs.size
}

/** The library after the console filter is applied. */
data class FilteredLibrary(
    val query: String = "",
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val genres: List<Genre> = emptyList(),
)

/**
 * Bridges [MusicRepository] (the backend) to Compose: produces sorted lists, the folder tree and
 * the instant console filter.
 */
@HiltViewModel
class LibraryViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val listSettings: ListSettings,
    private val hiddenSongs: HiddenSongs,
    private val playStats: PlayStats,
) : ViewModel(), MusicRepository.UpdateListener {
    private var rebuildJob: Job? = null

    val hiddenEntries: StateFlow<List<HiddenSongs.Entry>> = hiddenSongs.entries

    private val _snapshot = MutableStateFlow(LibrarySnapshot())
    val snapshot: StateFlow<LibrarySnapshot> = _snapshot

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    @OptIn(FlowPreview::class)
    val filtered: StateFlow<FilteredLibrary> =
        combine(_snapshot, _query.debounce(40)) { snap, q -> filter(snap, q) }
            .flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                FilteredLibrary(),
            )

    /** Play counts of the songs in the current library. */
    val plays: StateFlow<Map<Song, PlayStat>> =
        combine(_snapshot, playStats.all) { snap, stats -> playStats.resolve(snap.songs, stats) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        musicRepository.addUpdateListener(this)
        // Emits right away, so this also does the first build.
        viewModelScope.launch { hiddenSongs.entries.collect { rebuild() } }
    }

    override fun onCleared() {
        musicRepository.removeUpdateListener(this)
    }

    override fun onMusicChanges(changes: MusicRepository.Changes) {
        rebuild()
    }

    /** Remove every occurrence of [song] from [playlist]. */
    fun removeFromPlaylist(playlist: Playlist, song: Song) {
        viewModelScope.launch(Dispatchers.IO) {
            musicRepository.rewritePlaylist(playlist, playlist.songs.filterNot { it == song })
        }
    }

    /** Put [playlist] back to exactly [songs] (used by "desfazer"). */
    fun restorePlaylist(playlist: Playlist, songs: List<Song>) {
        viewModelScope.launch(Dispatchers.IO) {
            // The playlist may have been deleted in the meantime; nothing to restore then.
            val current =
                musicRepository.library?.playlists?.firstOrNull { it.uid == playlist.uid }
                    ?: return@launch
            runCatching { musicRepository.rewritePlaylist(current, songs) }
                .onFailure { L.e(it, "Unable to restore playlist ${playlist.uid}") }
        }
    }

    fun hide(song: Song) = hiddenSongs.hide(song)

    fun restoreHidden(entry: HiddenSongs.Entry) = hiddenSongs.restore(entry)

    fun restoreAllHidden() = hiddenSongs.restoreAll()

    fun setQuery(query: String) {
        _query.value = query
    }

    private fun rebuild() {
        val library = musicRepository.library ?: return
        rebuildJob?.cancel()
        rebuildJob =
            viewModelScope.launch(Dispatchers.Default) {
                val hiddenList = hiddenSongs.entries.value
                val hidden =
                    library.songs.filterTo(HashSet()) { hiddenSongs.isHidden(it, hiddenList) }
                val songs = listSettings.songSort.songs(library.songs.visible(hidden))
                val albums =
                    listSettings.albumSort.albums(
                        library.albums.filter { a -> a.songs.any { it !in hidden } },
                    )
                val artists =
                    listSettings.artistSort.artists(
                        library.artists.filter { a -> a.songs.any { it !in hidden } },
                    )
                val playlists = listSettings.playlistSort.playlists(library.playlists)
                val genres =
                    listSettings.genreSort.genres(
                        library.genres.filter { g -> g.songs.any { it !in hidden } },
                    )

                val folders =
                    songs
                        .groupBy { it.path.directory }
                        .map { (dir, dirSongs) ->
                            val full = dir.resolve(context)
                            Folder(
                                name = dir.name ?: full,
                                fullPath = full,
                                songs =
                                    dirSongs.sortedWith(
                                        compareBy({ it.disc?.number }, { it.track }),
                                    ),
                            )
                        }
                        .sortedBy { it.fullPath.lowercase() }

                val keys = songs.associateWith { song ->
                    normalize(
                        buildString {
                            append(song.name.resolve(context))
                            append(' ')
                            append(song.artists.resolveNames(context))
                            append(' ')
                            append(song.album.name.resolve(context))
                            append(' ')
                            append(song.format.resolve(context))
                            append(' ')
                            append(song.path.directory.name ?: "")
                        },
                    )
                }

                ensureActive()
                _snapshot.value =
                    LibrarySnapshot(
                        songs,
                        albums,
                        artists,
                        playlists,
                        folders,
                        genres,
                        keys,
                        hidden,
                    )
            }
    }

    private fun filter(snap: LibrarySnapshot, rawQuery: String): FilteredLibrary {
        val q = normalize(rawQuery.trim())
        if (q.isEmpty()) {
            return FilteredLibrary(
                "",
                snap.songs,
                snap.albums,
                snap.artists,
                snap.playlists,
                snap.folders,
                snap.genres,
            )
        }
        val terms = q.split(' ').filter { it.isNotEmpty() }
        fun matches(text: String) = terms.all { text.contains(it) }

        return FilteredLibrary(
            query = rawQuery,
            songs = snap.songs.filter { matches(snap.searchKeys[it] ?: "") },
            albums =
                snap.albums.filter {
                    matches(
                        normalize(
                            it.name.resolve(context) + " " + it.artists.resolveNames(context),
                        ),
                    )
                },
            artists = snap.artists.filter { matches(normalize(it.name.resolve(context))) },
            playlists = snap.playlists.filter { matches(normalize(it.name.resolve(context))) },
            folders = snap.folders.filter { matches(normalize(it.fullPath)) },
            genres = snap.genres.filter { matches(normalize(it.name.resolve(context))) },
        )
    }

    private fun normalize(s: String) = s.foldAccents()
}
