/*
 * Copyright (c) 2026 wdlctrl
 * HomeScreen.kt is part of akoue, a fork of Auxio.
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

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Inter
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Genre
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song

enum class HomeTab(@StringRes val title: Int) {
    TRACKS(R.string.ak_tab_tracks),
    ALBUMS(R.string.ak_tab_albums),
    ARTISTS(R.string.ak_tab_artists),
    GENRES(R.string.ak_tab_genres),
    PLAYLISTS(R.string.ak_tab_playlists),
    FOLDERS(R.string.ak_tab_folders),
}

/** Actions the home screen needs from the outside world (ViewModels). */
class HomeActions(
    val playSong: (Song, List<Song>) -> Unit,
    val playAlbum: (Album) -> Unit,
    val playArtist: (Artist) -> Unit,
    val playGenre: (Genre) -> Unit,
    val playPlaylist: (Playlist) -> Unit,
    val importPlaylist: () -> Unit,
    val createPlaylist: () -> Unit,
    val songMenu: (Song) -> Unit,
)

@Composable
fun HomeScreen(
    snapshot: LibrarySnapshot,
    filtered: FilteredLibrary,
    query: String,
    onQuery: (String) -> Unit,
    currentSong: Song?,
    indexingLabel: String?,
    actions: HomeActions,
) {
    val app = LocalAppState.current
    val tabs = UiPrefs.visibleTabs
    val pager = rememberPagerState { tabs.size }
    // Tabs may be hidden in settings while we were on the last page.
    val page = pager.currentPage.coerceAtMost(tabs.lastIndex)
    val scope = rememberCoroutineScope()
    // The library is on its way: say nothing rather than flash "0 tracks" and "nothing here".
    // The unfiltered list follows the snapshot a moment later, so wait for that one too.
    val listPending =
        filtered.query.isEmpty() && filtered.songs.isEmpty() && snapshot.songs.isNotEmpty()
    val loading = (!snapshot.loaded && indexingLabel == null) || listPending

    Column(Modifier.fillMaxSize()) {
        // Status line: "● INDEX: 1.500 FAIXAS"
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(6.dp)
                    .background(
                        if (indexingLabel == null) Z.accent else Z.warn,
                        RoundedCornerShape(50),
                    ),
            )
            ConsoleLabel(
                indexingLabel
                    ?: if (loading) ""
                    else
                        stringResource(
                            R.string.ak_c_index_tracks,
                            formatCount(snapshot.totalSongs),
                        ),
                Modifier.padding(start = 8.dp).weight(1f),
            )
            IconBtn(
                Icons.Settings,
                onClick = { app.push(Route.Settings) },
                size = 32,
                iconSize = 18,
                tint = Z.muted,
            )
        }

        PanoramaHeader(
            titles = tabs.map { stringResource(it.title) },
            page = page,
            offset = pager.currentPageOffsetFraction,
            onSelect = { scope.launch { pager.animateScrollToPage(it) } },
        )

        // Sub-bar: context counter + batch toggle
        Column(Modifier.padding(horizontal = 20.dp)) {
            HorizontalDivider(color = Z.fill, thickness = 1.dp)
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp).height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (loading) "" else counterFor(tabs[page], snapshot, filtered),
                    style = mono(11, Z.muted).copy(letterSpacing = 0.8.sp),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                when (tabs[page]) {
                    HomeTab.TRACKS -> {
                        ConsoleButton(
                            stringResource(UiPrefs.songSort.label),
                            onClick = { UiPrefs.chooseSongSort(UiPrefs.songSort.next) },
                            active = true,
                        )
                        Spacer(Modifier.size(6.dp))
                        ConsoleButton(
                            stringResource(
                                if (app.batchMode) R.string.ak_c_batch_done
                                else R.string.ak_c_batch_select,
                            ),
                            onClick = { app.toggleBatch() },
                            active = app.batchMode,
                        )
                    }
                    HomeTab.PLAYLISTS -> {
                        ConsoleButton(
                            stringResource(R.string.ak_c_import),
                            onClick = actions.importPlaylist,
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            stringResource(R.string.ak_c_new_playlist),
                            style = mono(11, Z.onFg, FontWeight.Medium),
                            modifier =
                                Modifier.background(Z.fg, RoundedCornerShape(8.dp))
                                    .clickable(onClick = actions.createPlaylist)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    else -> {}
                }
            }
        }

        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().weight(1f),
            beyondViewportPageCount = 1,
            key = { tabs[it].name },
        ) { index ->
            if (loading) return@HorizontalPager
            when (tabs[index]) {
                HomeTab.TRACKS -> TracksPage(filtered, currentSong, actions)
                HomeTab.ALBUMS ->
                    SimpleList(
                        filtered.albums,
                        key = { it.uid.toString() },
                        emptyText = emptyText(filtered.query, R.string.ak_c_no_match_album),
                    ) {
                        AlbumRow(
                            it,
                            onClick = { app.push(Route.AlbumDetail(it)) },
                            onPlay = { actions.playAlbum(it) },
                        )
                    }
                HomeTab.ARTISTS ->
                    SimpleList(
                        filtered.artists,
                        key = { it.uid.toString() },
                        emptyText = emptyText(filtered.query, R.string.ak_c_no_match_artist),
                    ) {
                        ArtistRow(
                            it,
                            onClick = { app.push(Route.ArtistDetail(it)) },
                            onPlay = { actions.playArtist(it) },
                        )
                    }
                HomeTab.GENRES ->
                    SimpleList(
                        filtered.genres,
                        key = { it.uid.toString() },
                        emptyText = emptyText(filtered.query, R.string.ak_c_no_match_genre),
                    ) {
                        GenreRow(
                            it,
                            onClick = { app.push(Route.GenreDetail(it)) },
                            onPlay = { actions.playGenre(it) },
                        )
                    }
                HomeTab.PLAYLISTS ->
                    SimpleList(
                        filtered.playlists,
                        key = { it.uid.toString() },
                        spacing = 10,
                        horizontal = 20,
                        emptyText =
                            if (filtered.query.isEmpty()) stringResource(R.string.ak_c_no_playlists)
                            else emptyText(filtered.query, R.string.ak_c_no_match_playlist),
                    ) {
                        PlaylistCard(
                            it,
                            onOpen = { app.push(Route.PlaylistDetail(it)) },
                            onPlay = { actions.playPlaylist(it) },
                            onMenu = { app.playlistMenu = PlaylistMenu(it) },
                        )
                    }
                HomeTab.FOLDERS ->
                    SimpleList(
                        filtered.folders,
                        key = { it.key },
                        spacing = 8,
                        horizontal = 20,
                        emptyText = emptyText(filtered.query, R.string.ak_c_no_match_folder),
                    ) {
                        FolderRow(it) { app.push(Route.FolderDetail(it.key)) }
                    }
            }
        }

        // Filter in the thumb zone, right above the mini player.
        ConsoleSearch(query, onQuery, snapshot.totalSongs.takeUnless { loading })
    }
}

@Composable
private fun emptyText(query: String, @StringRes noMatch: Int) =
    if (query.isEmpty()) stringResource(R.string.ak_c_empty) else stringResource(noMatch, query)

@Composable
private fun counterFor(tab: HomeTab, snap: LibrarySnapshot, f: FilteredLibrary): String {
    val filtering = f.query.isNotEmpty()
    return when (tab) {
        HomeTab.TRACKS ->
            if (filtering) plural(R.plurals.ak_c_filter_tracks, f.songs.size)
            else
                stringResource(
                    R.string.ak_c_showing_of,
                    formatCount(f.songs.size),
                    formatCount(snap.songs.size),
                )
        HomeTab.ALBUMS ->
            if (filtering) plural(R.plurals.ak_c_filter_albums, f.albums.size)
            else plural(R.plurals.ak_albums, snap.albums.size)
        HomeTab.ARTISTS ->
            if (filtering) plural(R.plurals.ak_c_filter_artists, f.artists.size)
            else plural(R.plurals.ak_artists, snap.artists.size)
        HomeTab.GENRES ->
            if (filtering) plural(R.plurals.ak_c_filter_genres, f.genres.size)
            else plural(R.plurals.ak_genres, snap.genres.size)
        HomeTab.PLAYLISTS -> plural(R.plurals.ak_playlists, f.playlists.size)
        HomeTab.FOLDERS ->
            stringResource(R.string.ak_c_folders_indexed, formatCount(f.folders.size))
    }
}

@Composable
private fun TracksPage(filtered: FilteredLibrary, currentSong: Song?, actions: HomeActions) {
    val app = LocalAppState.current
    val context = LocalContext.current
    if (filtered.songs.isEmpty()) {
        EmptyState(emptyText(filtered.query, R.string.ak_c_no_match_track))
        return
    }
    val plays = LocalPlays.current
    val sort = UiPrefs.songSort
    val songs =
        // Play counts change often and only matter to one of the orders.
        remember(filtered.songs, plays.takeIf { sort == SongSort.PLAYS }, sort) {
            val byTitle = compareBy<Song> { it.name }
            val byAlbum = compareBy<Song>({ it.album.name }, { it.disc?.number }, { it.track })
            when (sort) {
                SongSort.TITLE -> filtered.songs.sortedWith(byTitle)
                SongSort.ARTIST ->
                    filtered.songs.sortedWith(
                        compareBy<Song> { it.artists.firstOrNull()?.name }
                            .then(byAlbum)
                            .then(byTitle),
                    )
                SongSort.GENRE ->
                    filtered.songs.sortedWith(
                        compareBy<Song>(
                                { it.genres.firstOrNull()?.name },
                                { it.artists.firstOrNull()?.name },
                            )
                            .then(byTitle),
                    )
                SongSort.PLAYS ->
                    filtered.songs.sortedWith(
                        compareByDescending<Song> { plays[it]?.count ?: 0 }
                            .thenByDescending { plays[it]?.lastPlayedMs ?: 0 }
                            .then(byTitle),
                    )
            }
        }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 72.dp),
    ) {
        items(songs, key = { it.uid.toString() }) { song ->
            SongRow(
                song = song,
                isCurrent = song == currentSong,
                batchMode = app.batchMode,
                isSelected = app.selected.contains(song),
                onClick = {
                    if (app.batchMode) app.toggleSelected(song) else actions.playSong(song, songs)
                },
                onLongClick = {
                    if (app.batchMode) app.toggleSelected(song) else actions.songMenu(song)
                },
                onAdd = {
                    app.openDrawerFor(song, song.fullLabel(context))
                },
            )
            HorizontalDivider(color = Z.fill.copy(alpha = 0.6f), thickness = 1.dp)
        }
    }
}

@Composable
fun <T> SimpleList(
    items: List<T>,
    spacing: Int = 2,
    horizontal: Int = 8,
    emptyText: String,
    /** Stable identity per item, so rows keep their state when the list is filtered or resorted. */
    key: (T) -> Any,
    row: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) {
        EmptyState(emptyText)
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(start = horizontal.dp, end = horizontal.dp, top = 4.dp, bottom = 72.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.dp),
    ) {
        items(items, key = key) { row(it) }
    }
}

@Composable
fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize().padding(top = 64.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            text,
            style = mono(13, Z.muted),
            textAlign = TextAlign.Center,
        )
    }
}

// Console search: "> filtrar 1.500 faixas, artistas..."  [ESC]

@Composable
private fun ConsoleSearch(query: String, onQuery: (String) -> Unit, total: Int?) {
    var focused by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val shape = RoundedCornerShape(12.dp)
    // Local TextFieldValue so inserting an operator from a chip puts the cursor at the end.
    var field by remember { mutableStateOf(TextFieldValue(query)) }
    if (field.text != query) field = TextFieldValue(query, TextRange(query.length))

    fun insert(op: String) {
        val base = query.trimEnd()
        onQuery(if (base.isEmpty()) op else "$base $op")
    }

    Column(Modifier.fillMaxWidth()) {
        if (focused && (help || query.trim() == "?")) FilterHelp()
        if (focused) {
            Row(
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip("?", active = help) { help = !help }
                FilterQuery.SUGGESTIONS.forEach { op -> FilterChip(op) { insert(op) } }
            }
        }
        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp)
                .fillMaxWidth()
                .background(Z.field, shape)
                .border(1.dp, if (focused) Z.muted else Z.border.copy(alpha = 0.9f), shape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                ">",
                style = mono(14, Z.accentText, FontWeight.Medium),
                modifier = Modifier.padding(end = 8.dp),
            )
            Box(Modifier.weight(1f)) {
                if (query.isEmpty() && total != null) {
                    Text(
                        stringResource(R.string.ak_c_filter_hint, formatCount(total)),
                        style = mono(14, Z.faint),
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = field,
                    onValueChange = {
                        field = it
                        if (it.text != query) onQuery(it.text)
                    },
                    singleLine = true,
                    textStyle = mono(14, Z.fg),
                    cursorBrush = SolidColor(Z.accentText),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                )
            }
            if (query.isNotEmpty()) {
                Text(
                    "[ESC]",
                    style = mono(11, Z.muted),
                    modifier =
                        Modifier.padding(start = 6.dp).clickable {
                            onQuery("")
                            help = false
                            focus.clearFocus()
                        },
                )
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, active: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Text(
        label,
        style = mono(12, if (active) Z.accentText else Z.body),
        modifier =
            Modifier.background(Z.field, shape)
                .border(1.dp, if (active) Z.accentText else Z.border, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** The filter's query language, one example per line. */
@Composable
private fun FilterHelp() {
    val lines =
        listOf(
            "ext:flac,alac" to R.string.ak_f_help_ext,
            "kbps:>300" to R.string.ak_f_help_kbps,
            "khz:>=96" to R.string.ak_f_help_khz,
            "year:1990..1999" to R.string.ak_f_help_year,
            "dur:<3m" to R.string.ak_f_help_dur,
            "path:rock" to R.string.ak_f_help_path,
            "artist: album: genre: title:" to R.string.ak_f_help_fields,
            "plays:0" to R.string.ak_f_help_plays,
            "added:<30d" to R.string.ak_f_help_added,
            "last:>180d" to R.string.ak_f_help_last,
            "is:lossless" to R.string.ak_f_help_is,
            "-ext:mp3" to R.string.ak_f_help_not,
            "artist:\"pink floyd\"" to R.string.ak_f_help_quotes,
        )
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp)
            .fillMaxWidth()
            .background(Z.field, shape)
            .border(1.dp, Z.border, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        lines.forEach { (example, description) ->
            Row {
                Text(example, style = mono(12, Z.accentText), modifier = Modifier.weight(1f))
                Text(
                    stringResource(description),
                    style = mono(12, Z.muted),
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
            }
        }
    }
}

// Panorama header: giant thin titles that slide with the pager, the next one peeking in grey.

@Composable
private fun PanoramaHeader(
    titles: List<String>,
    page: Int,
    offset: Float,
    onSelect: (Int) -> Unit,
) {
    // Keyed on the titles: tabs can be hidden or reordered in settings.
    val widths =
        remember(titles) { mutableStateListOf<Int>().apply { repeat(titles.size) { add(0) } } }
    // Scroll position = sum of widths of the titles before the (fractional) current page.
    val position = page + offset
    val base = position.toInt().coerceIn(0, titles.lastIndex)
    val frac = position - base
    var shift = 0f
    for (i in 0 until base) shift += widths[i]
    if (base < titles.size) shift += widths[base] * frac

    // Extra offset from dragging the titles themselves, so the user can peek at the other tabs
    // without switching. It springs back as soon as the pager moves.
    val free = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val maxShift = (widths.sum() - (widths.lastOrNull() ?: 0)).toFloat().coerceAtLeast(0f)
    val lower = -shift
    val upper = maxShift - shift
    val moving = offset != 0f
    LaunchedEffect(page, moving) { if (free.value != 0f) free.animateTo(0f, spring()) }

    Box(
        Modifier.fillMaxWidth()
            .padding(start = 20.dp, top = 2.dp, bottom = 10.dp)
            .draggable(
                orientation = Orientation.Horizontal,
                state =
                    rememberDraggableState { delta ->
                        scope.launch {
                            free.snapTo((free.value - delta).coerceIn(lower, upper))
                        }
                    },
                onDragStopped = { velocity ->
                    free.updateBounds(lower, upper)
                    try {
                        free.animateDecay(-velocity, exponentialDecay())
                    } finally {
                        free.updateBounds(null, null)
                    }
                },
            ),
    ) {
        Row(
            Modifier.graphicsLayer { translationX = -(shift + free.value) }
                .wrapContentWidth(Alignment.Start, unbounded = true),
        ) {
            titles.forEachIndexed { i, title ->
                val distance = abs(position - i).coerceAtMost(1f)
                Text(
                    title,
                    fontFamily = Inter,
                    fontWeight = FontWeight.ExtraLight,
                    fontSize = 53.sp,
                    letterSpacing = (-2.1).sp,
                    lineHeight = 53.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = lerp(Z.fg, Z.borderStrong, distance),
                    modifier =
                        Modifier.onSizeChanged { widths[i] = it.width }
                            .padding(end = 28.dp)
                            .clickable { onSelect(i) },
                )
            }
        }
    }
}
