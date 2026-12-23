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
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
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
import kotlinx.coroutines.withContext
import org.oxycblt.auxio.list.ListSettings
import org.oxycblt.auxio.music.MusicRepository
import org.oxycblt.auxio.music.resolve
import org.oxycblt.auxio.music.resolveNames
import org.oxycblt.auxio.stats.PlayStat
import org.oxycblt.auxio.stats.PlayStats
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Genre
import org.oxycblt.musikr.Music
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song
import org.oxycblt.musikr.tag.Name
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
    /** What plain words in the filter match on albums, artists, playlists and genres. */
    val nameKeys: Map<Music, String> = emptyMap(),
    /** The same for folders, by [Folder.key]. */
    val folderKeys: Map<String, String> = emptyMap(),
    /** What the console filter's operators look at, per song. */
    val facts: Map<Song, SongFacts> = emptyMap(),
    /** Songs removed from the library by the user (still on disk). */
    val hidden: Set<Song> = emptySet(),
    /** False until the first library arrives: empty lists mean "not yet", not "nothing". */
    val loaded: Boolean = false,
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
    private val playlistCovers: PlaylistCovers,
) : ViewModel(), MusicRepository.UpdateListener {
    private var rebuildJob: Job? = null

    val hiddenEntries: StateFlow<List<HiddenSongs.Entry>> = hiddenSongs.entries

    /** Covers the user picked for playlists. */
    val playlistCoverFiles: StateFlow<Map<String, File>> = playlistCovers.files

    private val _snapshot = MutableStateFlow(LibrarySnapshot())
    val snapshot: StateFlow<LibrarySnapshot> = _snapshot

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    /** Play counts of the songs in the current library. */
    val plays: StateFlow<Map<Song, PlayStat>> =
        combine(_snapshot, playStats.all) { snap, stats -> playStats.resolve(snap.songs, stats) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    @OptIn(FlowPreview::class)
    val filtered: StateFlow<FilteredLibrary> =
        combine(_snapshot, _query.debounce { if (it.isEmpty()) 0L else 40L }, plays) { snap, q, p ->
                filter(snap, q, p)
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                FilteredLibrary(),
            )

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

    /** Use the image at [uri] as the cover of [playlist]; [onDone] gets false on failure. */
    fun setPlaylistCover(playlist: Playlist, uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(playlistCovers.set(playlist, uri)) }
    }

    fun clearPlaylistCover(playlist: Playlist) = playlistCovers.clear(playlist)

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
                val hidden = library.songs.filterTo(HashSet(), hiddenSongs.matcher(hiddenList))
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

                // The search index below takes longer than everything above. On the first load, put
                // the lists on screen without waiting for it.
                if (!_snapshot.value.loaded) {
                    ensureActive()
                    _snapshot.value =
                        LibrarySnapshot(
                            songs,
                            albums,
                            artists,
                            playlists,
                            folders,
                            genres,
                            hidden = hidden,
                            loaded = true,
                        )
                }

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

                val facts = songs.associateWith { song -> factsOf(song, keys[song] ?: "") }

                // Computed once here instead of on every keystroke in the filter.
                val nameKeys = HashMap<Music, String>()
                albums.forEach {
                    nameKeys[it] =
                        normalize(it.name.resolve(context) + " " + it.artists.resolveNames(context))
                }
                (artists + playlists + genres).forEach {
                    nameKeys[it] = normalize(it.name.resolve(context))
                }
                val folderKeys = folders.associate { it.key to normalize(it.fullPath) }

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
                        nameKeys,
                        folderKeys,
                        hidden = hidden,
                        facts = facts,
                        loaded = true,
                    )
            }
    }

    private fun filter(
        snap: LibrarySnapshot,
        rawQuery: String,
        plays: Map<Song, PlayStat>,
    ): FilteredLibrary {
        val query = FilterQuery.parse(rawQuery.trim())
        if (query.isEmpty) {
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
        val now = System.currentTimeMillis()
        val songs =
            snap.songs.filter { song ->
                val facts = snap.facts[song] ?: return@filter false
                query.matches(facts, plays[song].toFacts(), now)
            }

        if (query.hasOperators) {
            // Operators describe songs, so every other tab shows what contains a matching song:
            // "year:1990..1999" on the albums tab lists the albums from the nineties.
            val hits = songs.toHashSet()
            fun hasHit(items: Collection<Song>) = items.any { it in hits }
            return FilteredLibrary(
                query = rawQuery,
                songs = songs,
                albums = snap.albums.filter { hasHit(it.songs) },
                artists = snap.artists.filter { hasHit(it.songs) },
                playlists = snap.playlists.filter { hasHit(it.songs) },
                folders = snap.folders.filter { hasHit(it.songs) },
                genres = snap.genres.filter { hasHit(it.songs) },
            )
        }

        // Plain words: the other tabs match on their own names, as before.
        fun matches(text: String) =
            query.terms.all { term ->
                val word = (term.condition as FilterQuery.Condition.Text).word
                term.negated != text.contains(word)
            }
        return FilteredLibrary(
            query = rawQuery,
            songs = songs,
            albums = snap.albums.filter { matches(snap.nameKeys[it].orEmpty()) },
            artists = snap.artists.filter { matches(snap.nameKeys[it].orEmpty()) },
            playlists = snap.playlists.filter { matches(snap.nameKeys[it].orEmpty()) },
            folders = snap.folders.filter { matches(snap.folderKeys[it.key].orEmpty()) },
            genres = snap.genres.filter { matches(snap.nameKeys[it].orEmpty()) },
        )
    }

    private fun factsOf(song: Song, text: String): SongFacts {
        val dir = song.path.directory
        val fileExt = song.path.name?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val shortName = song.format.shortName().lowercase()
        return SongFacts(
            text = text,
            title = normalize(song.name.resolve(context)),
            artist = normalize(song.artists.resolveNames(context)),
            album = normalize(song.album.name.resolve(context)),
            genre = normalize(song.genres.resolveNames(context)),
            path = normalize(dir.resolve(context) + "/" + (song.path.name ?: "")),
            ext =
                if (fileExt.isEmpty() || fileExt == shortName) shortName else "$shortName $fileExt",
            kbps = song.bitrateKbps,
            khz = song.sampleRateHz / 1000.0,
            year = song.date?.year,
            durationMs = song.durationMs,
            addedMs = song.addedMs,
            lossless = song.format.isLossless,
        )
    }

    /** Songs similar to [song], starting with it. Just [song] when nothing is similar. */
    suspend fun radio(song: Song): List<Song> {
        val songs = _snapshot.value.songs
        return withContext(Dispatchers.Default) { Radio.build(song, songs) { radioFactsOf(it) } }
    }

    private fun radioFactsOf(song: Song) =
        RadioFacts(
            artists =
                (song.artists + song.album.artists)
                    .filter { it.name is Name.Known }
                    .map { it.uid }
                    .distinct(),
            genres = Radio.genreWords(song.genres.mapNotNull { (it.name as? Name.Known)?.raw }),
            year = song.date?.year,
            folder = song.path.directory,
        )

    private fun normalize(s: String) = s.foldAccents()
}

private fun PlayStat?.toFacts() =
    if (this == null || count <= 0) PlayFacts()
    else PlayFacts(count, lastPlayedMs.takeIf { it > 0 })
