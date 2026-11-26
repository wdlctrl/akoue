/*
 * Copyright (c) 2026 wdlctrl
 * DetailScreens.kt is part of akoue, a fork of Auxio.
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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.oxycblt.auxio.compose.theme.Inter
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.auxio.list.sort.Sort
import org.oxycblt.auxio.music.resolve
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Genre
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song

/** Actions available to detail screens. */
class DetailActions(
    /** Play [song] within the given ordered context list. */
    val playIn: (Song, List<Song>) -> Unit,
    val playAll: (List<Song>, shuffle: Boolean) -> Unit,
    val playlistMenu: (Playlist) -> Unit,
    /** Open the long-press menu; [Playlist] is set when inside that playlist. */
    val songMenu: (Song, Playlist?) -> Unit,
)

internal val AlbumSongSort = Sort(Sort.Mode.ByDisc, Sort.Direction.ASCENDING)

@Composable
fun AlbumDetail(album: Album, currentSong: Song?, actions: DetailActions) {
    val context = LocalContext.current
    val songs = AlbumSongSort.songs(album.songs.visible(LocalHidden.current))
    val name = album.label(context)
    DetailScaffold(
        crumb = "ÁLBUM // ${album.releaseType.resolve(context).uppercase()}",
        title = name,
        subtitle =
            listOfNotNull(album.artistLabel(context), album.yearLabel(context))
                .joinToString("  •  "),
        meta =
            "${plural(songs.size, "faixa", "faixas")} • ${formatTime(songs.sumOf { it.durationMs })}",
        header = {
            Artwork(
                album.covers.prominent(),
                codeFor(album.artistLabel(context), songs.firstOrNull()?.track),
                listOfNotNull(name, album.yearLabel(context)).joinToString(" // "),
                size = 148.dp,
                corner = 14.dp,
            )
        },
        onPlay = { actions.playAll(songs, false) },
        onShuffle = { actions.playAll(songs, true) },
    ) {
        songList(songs, currentSong, actions, Numbering.TRACK)
    }
}

@Composable
fun ArtistDetail(
    artist: Artist,
    currentSong: Song?,
    actions: DetailActions,
    onAlbum: (Album) -> Unit,
) {
    val context = LocalContext.current
    val hidden = LocalHidden.current
    val songs = artistSongOrder(artist, hidden)
    val plays = LocalPlays.current
    val top =
        songs
            .filter { (plays[it]?.count ?: 0) > 0 }
            .sortedByDescending { plays[it]?.count ?: 0 }
            .take(5)
    val albums =
        artist.explicitAlbums
            .filter { a -> a.songs.any { it !in hidden } }
            .sortedByDescending { it.dates?.max }
    DetailScaffold(
        crumb = "ARTISTA",
        title = artist.label(context),
        subtitle = artist.summary(hidden),
        meta = formatTime(songs.sumOf { it.durationMs }),
        header = null,
        onPlay = { actions.playAll(songs, false) },
        onShuffle = { actions.playAll(songs, true) },
    ) {
        if (top.isNotEmpty() && songs.size > 1) {
            item { SectionLabel("MAIS TOCADAS") }
            songList(top, currentSong, actions, keyPrefix = "top")
        }
        if (albums.isNotEmpty()) {
            item { SectionLabel("ÁLBUNS") }
            items(albums, key = { "a" + it.uid }) { album ->
                AlbumRow(
                    album,
                    onClick = { onAlbum(album) },
                    onPlay = {
                        actions.playAll(AlbumSongSort.songs(album.songs.visible(hidden)), false)
                    },
                )
            }
            item { SectionLabel("FAIXAS") }
        } else if (top.isNotEmpty() && songs.size > 1) {
            item { SectionLabel("FAIXAS") }
        }
        songList(songs, currentSong, actions)
    }
}

@Composable
fun PlaylistDetail(playlist: Playlist, currentSong: Song?, actions: DetailActions) {
    val context = LocalContext.current
    val songs = playlist.songs.visible(LocalHidden.current)
    DetailScaffold(
        crumb = "PLAYLIST",
        title = playlist.label(context),
        subtitle = plural(songs.size, "faixa", "faixas"),
        meta = formatTime(songs.sumOf { it.durationMs }),
        header = null,
        onPlay = { actions.playAll(songs, false) },
        onShuffle = { actions.playAll(songs, true) },
        extra = { ConsoleButton("[opções]", onClick = { actions.playlistMenu(playlist) }) },
    ) {
        if (songs.isEmpty()) {
            item {
                Text(
                    "playlist vazia. arraste uma faixa para a direita\nou toque em + para adicionar.",
                    style = mono(12, Z.Zinc500),
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
        songList(songs, currentSong, actions, Numbering.POSITION, playlist = playlist)
    }
}

@Composable
fun GenreDetail(
    genre: Genre,
    currentSong: Song?,
    actions: DetailActions,
    onArtist: (Artist) -> Unit,
) {
    val context = LocalContext.current
    val hidden = LocalHidden.current
    val songs =
        AlbumSongSort.songs(genre.songs.visible(hidden))
            .sortedWith(
                compareBy<Song> { it.artists.firstOrNull()?.name }
                    .thenByDescending { it.album.dates?.max }
                    .thenBy { it.album.name }
                    .thenBy { it.disc?.number }
                    .thenBy { it.track },
            )
    val artists =
        genre.artists
            .filter { a -> a.songs.any { it !in hidden } }
            .sortedBy { it.label(context).lowercase() }
    DetailScaffold(
        crumb = "GÊNERO",
        title = genre.label(context),
        subtitle =
            listOf(
                    plural(artists.size, "artista", "artistas"),
                    plural(songs.size, "faixa", "faixas"),
                )
                .joinToString("  •  "),
        meta = formatTime(songs.sumOf { it.durationMs }),
        header = null,
        onPlay = { actions.playAll(songs, false) },
        onShuffle = { actions.playAll(songs, true) },
    ) {
        if (artists.size > 1) {
            item { SectionLabel("ARTISTAS") }
            items(artists, key = { "ar" + it.uid }) { artist ->
                ArtistRow(
                    artist,
                    onClick = { onArtist(artist) },
                    onPlay = { actions.playAll(artistSongOrder(artist, hidden), false) },
                )
            }
            item { SectionLabel("FAIXAS") }
        }
        songList(songs, currentSong, actions)
    }
}

@Composable
fun FolderDetail(folder: Folder, currentSong: Song?, actions: DetailActions) {
    DetailScaffold(
        crumb = folder.fullPath.uppercase(),
        title = folder.name,
        subtitle = plural(folder.songs.size, "faixa", "faixas"),
        meta = formatTime(folder.songs.sumOf { it.durationMs }),
        header = null,
        onPlay = { actions.playAll(folder.songs, false) },
        onShuffle = { actions.playAll(folder.songs, true) },
    ) {
        songList(folder.songs, currentSong, actions)
    }
}

/** Artist songs, newest album first, then disc and track order. */
internal fun artistSongOrder(artist: Artist, hidden: Set<Song>): List<Song> =
    AlbumSongSort.songs(artist.songs.visible(hidden))
        .sortedWith(
            compareByDescending<Song> { it.album.dates?.max }
                .thenBy { it.album.name }
                .thenBy { it.disc?.number }
                .thenBy { it.track },
        )

/** What the number at the start of each row means. */
private enum class Numbering {
    NONE,
    /** The song's track number (albums). */
    TRACK,
    /** The position in the list (playlists). */
    POSITION,
}

private fun LazyListScope.songList(
    songs: List<Song>,
    currentSong: Song?,
    actions: DetailActions,
    numbering: Numbering = Numbering.NONE,
    playlist: Playlist? = null,
    keyPrefix: String = "s",
) {
    items(songs.size, key = { i -> "$keyPrefix$i-${songs[i].uid}" }) { i ->
        val song = songs[i]
        val app = LocalAppState.current
        val context = LocalContext.current
        SongRow(
            song = song,
            isCurrent = song == currentSong,
            batchMode = false,
            isSelected = false,
            leading =
                when (numbering) {
                    Numbering.NONE -> null
                    Numbering.TRACK -> "%02d".format(song.track ?: (i + 1))
                    Numbering.POSITION -> "%02d".format(i + 1)
                },
            onClick = { actions.playIn(song, songs) },
            onLongClick = { actions.songMenu(song, playlist) },
            onAdd = {
                app.openDrawerFor(song, song.fullLabel(context))
            },
        )
        HorizontalDivider(color = Z.Zinc900.copy(alpha = 0.6f), thickness = 1.dp)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = mono(11, Z.Zinc500).copy(letterSpacing = 1.5.sp),
        modifier = Modifier.padding(start = 12.dp, top = 18.dp, bottom = 6.dp),
    )
}

@Composable
private fun DetailScaffold(
    crumb: String,
    title: String,
    subtitle: String,
    meta: String?,
    header: (@Composable () -> Unit)?,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val app = LocalAppState.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 120.dp),
    ) {
        item {
            Column(
                Modifier.fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(
                        Icons.Back,
                        onClick = { app.pop() },
                        size = 36,
                        iconSize = 20,
                        tint = Z.Zinc400,
                    )
                    Text(
                        crumb,
                        style = mono(11, Z.Zinc500).copy(letterSpacing = 1.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                if (header != null) {
                    Spacer(Modifier.padding(top = 12.dp))
                    header()
                }
                Text(
                    title,
                    fontFamily = Inter,
                    fontWeight = FontWeight.ExtraLight,
                    fontSize = 40.sp,
                    lineHeight = 44.sp,
                    letterSpacing = (-1.5).sp,
                    color = Z.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Text(
                    subtitle,
                    style = sans(14, Z.Zinc400, FontWeight.Light),
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (meta != null)
                    Text(meta, style = mono(11, Z.Zinc600), modifier = Modifier.padding(top = 4.dp))
                Row(
                    Modifier.padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "▶ tocar",
                        style = mono(12, Z.Bg, FontWeight.Medium),
                        modifier =
                            Modifier.background(Z.White, RoundedCornerShape(10.dp))
                                .clickable(onClick = onPlay)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                    ConsoleButton("[aleatório]", onClick = onShuffle)
                    if (extra != null) extra()
                }
            }
            HorizontalDivider(
                color = Z.Zinc900,
                thickness = 1.dp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        content()
    }
}
