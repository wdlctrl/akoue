/*
 * Copyright (c) 2026 wdlctrl
 * AppRoot.kt is part of akoue, a fork of Auxio.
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

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.music.IndexingState
import org.oxycblt.auxio.music.MusicViewModel
import org.oxycblt.auxio.music.PlaylistDecision
import org.oxycblt.auxio.music.PlaylistMessage
import org.oxycblt.auxio.playback.PlaybackViewModel
import org.oxycblt.auxio.playback.dsToMs
import org.oxycblt.auxio.playback.msToDs
import org.oxycblt.auxio.playback.queue.QueueViewModel
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Genre
import org.oxycblt.musikr.IndexingProgress
import org.oxycblt.musikr.MusicParent
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song
import org.oxycblt.musikr.playlist.ExportConfig

@Composable
fun AppRoot() {
    val app = rememberAppState()
    val context = LocalContext.current

    val library: LibraryViewModel = hiltViewModel()
    val music: MusicViewModel = hiltViewModel()
    val playback: PlaybackViewModel = hiltViewModel()
    val queue: QueueViewModel = hiltViewModel()
    val source: SourceViewModel = hiltViewModel()
    val libraryPrefs: LibraryPrefsViewModel = hiltViewModel()

    val snapshot by library.snapshot.collectAsStateWithLifecycle()
    val filtered by library.filtered.collectAsStateWithLifecycle()
    val query by library.query.collectAsStateWithLifecycle()
    val indexing by music.indexingState.collectAsStateWithLifecycle()
    val sourceState by source.state.collectAsStateWithLifecycle()
    val libraryPrefsState by libraryPrefs.state.collectAsStateWithLifecycle()

    val song by playback.song.collectAsStateWithLifecycle()
    val isPlaying by playback.isPlaying.collectAsStateWithLifecycle()
    // Kept as State and read through a lambda: the position changes ten times a second, and only
    // the progress bars and clocks that read it should recompose, never this whole tree.
    val positionDs = playback.positionDs.collectAsStateWithLifecycle()
    val positionMs = remember(positionDs) { { positionDs.value.dsToMs() } }
    val repeatMode by playback.repeatMode.collectAsStateWithLifecycle()
    val shuffled by playback.isShuffled.collectAsStateWithLifecycle()
    val queueList by queue.queue.collectAsStateWithLifecycle()
    val queueIndex by queue.index.collectAsStateWithLifecycle()

    // Turning the phone sideways with something loaded opens the dock ("modo estante").
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    LaunchedEffect(landscape, song != null) {
        if (landscape && song != null) {
            app.queueOpen = false
            app.nowPlayingOpen = true
        }
    }

    val player = PlayerUi(song, isPlaying, positionMs, repeatMode, shuffled, queueList, queueIndex)
    val indexingLabel = indexingLabel(context, indexing)
    val configured = sourceState.configured

    // The now playing screen (and the dock, in landscape) covers everything. Once it is fully up,
    // drop the mini player below it: its animated bars would keep redrawing the screen unseen.
    val nowPlayingState = remember { MutableTransitionState(false) }
    nowPlayingState.targetState = app.nowPlayingOpen && song != null
    val nowPlayingCovers = nowPlayingState.isIdle && nowPlayingState.currentState

    // --- Playlist import / export through the Storage Access Framework ---
    var importTarget by remember { mutableStateOf<Playlist?>(null) }
    var pendingExport by remember { mutableStateOf<Pair<Playlist, ExportConfig>?>(null) }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) music.importPlaylist(uri, importTarget)
            importTarget = null
        }
    val exportLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
        ) { uri: Uri? ->
            val (pl, cfg) = pendingExport ?: return@rememberLauncherForActivityResult
            if (uri != null) music.exportPlaylist(pl, uri, cfg)
            pendingExport = null
        }
    // --- Playlist cover through the photo picker (falls back to the document picker) ---
    var coverTarget by remember { mutableStateOf<Playlist?>(null) }
    val coverLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            val pl = coverTarget
            coverTarget = null
            if (uri != null && pl != null)
                library.setPlaylistCover(pl, uri) { ok ->
                    if (!ok) app.showToast(context.getString(R.string.ak_b_cover_failed))
                }
        }
    val m3uTypes =
        arrayOf(
            "audio/x-mpegurl",
            "audio/mpegurl",
            "application/vnd.apple.mpegurl",
            "application/x-mpegurl",
            "audio/*",
            "*/*",
        )

    // --- Backend events -> toasts / follow-ups ---
    val message by music.playlistMessage.flow.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        val m = music.playlistMessage.consume() ?: return@LaunchedEffect
        messageText(context, m)?.let(app::showToast)
    }
    val decision by music.playlistDecision.flow.collectAsStateWithLifecycle()
    LaunchedEffect(decision) {
        // Accept the backend's playlist decisions without asking: a new import is created with
        // the name inside the file, and importing into a playlist only replaces its songs (the
        // backend proposes the file's name, which would silently rename the user's playlist).
        when (val d = music.playlistDecision.consume()) {
            is PlaylistDecision.New ->
                music.createPlaylist(
                    d.template ?: context.getString(R.string.ak_b_imported_playlist_name),
                    d.songs,
                    d.reason,
                )
            is PlaylistDecision.Rename ->
                music.renamePlaylist(d.playlist, d.playlist.name.raw, d.applySongs, d.reason)
            else -> {}
        }
    }

    val hidden = snapshot.hidden
    val plays by library.plays.collectAsStateWithLifecycle()
    val playlistCovers by library.playlistCoverFiles.collectAsStateWithLifecycle()
    val hiddenEntries by library.hiddenEntries.collectAsStateWithLifecycle()

    // --- Deleting files (may need the system's consent dialog) ---
    fun onDeleted() {
        app.showToast(context.getString(R.string.ak_b_file_deleted))
        music.refresh()
    }
    var pendingDelete by remember { mutableStateOf<Pair<Song, Boolean>?>(null) }
    val deleteScope = rememberCoroutineScope()
    val deleteLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            result ->
            val (s, retry) = pendingDelete ?: return@rememberLauncherForActivityResult
            pendingDelete = null
            if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
            if (!retry) {
                onDeleted()
            } else {
                // Android 10: consent granted, now the delete itself can go through.
                deleteScope.launch {
                    when (val r = SongDeleter.delete(context, s)) {
                        DeleteResult.Done -> onDeleted()
                        is DeleteResult.Failed ->
                            app.showToast(
                                context.getString(R.string.ak_b_delete_failed_reason, r.reason),
                            )
                        is DeleteResult.NeedsConsent ->
                            app.showToast(context.getString(R.string.ak_b_delete_failed))
                    }
                }
            }
        }

    // A playlist created from the drawer gets its UID only once it is in the library.
    val pendingQuick = UiPrefs.quickPlaylistPending
    LaunchedEffect(snapshot.playlists, pendingQuick) {
        if (pendingQuick == null) return@LaunchedEffect
        snapshot.playlists
            .lastOrNull {
                it.name.raw == pendingQuick &&
                    it.uid.toString() !in UiPrefs.quickPlaylistPreexisting
            }
            ?.let { UiPrefs.rememberQuickPlaylist(it.uid.toString()) }
    }

    /**
     * Cover double tap: add [s] to the last playlist songs were added to, without a dialog. Opens
     * the normal drawer when there is none yet. Returns true when the song was added.
     */
    fun quickAdd(s: Song): Boolean {
        val pl = snapshot.playlists.firstOrNull { it.uid.toString() == UiPrefs.quickPlaylist }
        if (pl == null) {
            app.openDrawerFor(s, s.fullLabel(context))
            return false
        }
        if (pl.songs.contains(s)) {
            app.showToast(context.getString(R.string.ak_b_already_in, pl.name.raw))
            return false
        }
        music.addToPlaylist(listOf(s), pl)
        app.showToast(
            context.getString(R.string.ak_b_added_to_playlist_count, formatCount(1), pl.name.raw),
            context.getString(R.string.ak_b_undo),
        ) {
            // The song wasn't in the playlist before, so removing every copy undoes exactly this.
            library.snapshot.value.playlists
                .firstOrNull { it.uid == pl.uid }
                ?.let { library.removeFromPlaylist(it, s) }
        }
        return true
    }

    /** Replace the queue with songs similar to [s]. If it is already playing, it plays on. */
    fun startRadio(s: Song) {
        deleteScope.launch {
            val songs = library.radio(s)
            if (songs.size < 2) {
                app.showToast(context.getString(R.string.ak_b_radio_empty))
                return@launch
            }
            playback.playAround(songs)
            app.showToast(context.getString(R.string.ak_b_radio_started, formatCount(songs.size)))
        }
    }

    fun deleteSong(s: Song) {
        deleteScope.launch {
            when (val r = SongDeleter.delete(context, s)) {
                DeleteResult.Done -> onDeleted()
                is DeleteResult.Failed ->
                    app.showToast(context.getString(R.string.ak_b_delete_failed_reason, r.reason))
                is DeleteResult.NeedsConsent -> {
                    pendingDelete = s to r.retry
                    deleteLauncher.launch(IntentSenderRequest.Builder(r.sender).build())
                }
            }
        }
    }

    // --- Actions ---
    /** Plays [parent] whole when nothing in it is hidden, otherwise only [visible]. */
    fun playParent(parent: MusicParent, visible: () -> List<Song>) {
        if (parent.songs.none { it in hidden }) {
            when (parent) {
                is Album -> playback.play(parent)
                is Artist -> playback.play(parent)
                is Genre -> playback.play(parent)
                is Playlist -> playback.play(parent)
            }
        } else {
            playback.play(visible())
        }
    }

    val playerActions =
        PlayerActions(
            toggle = playback::togglePlaying,
            next = playback::next,
            prev = playback::prev,
            seek = { ms -> playback.seekTo(ms.msToDs()) },
            shuffle = playback::toggleShuffled,
            repeat = playback::toggleRepeatMode,
            gotoQueue = queue::goto,
            removeFromQueue = queue::removeQueueDataItem,
        )

    val homeActions =
        HomeActions(
            playSong = playback::play,
            playAlbum = { playParent(it) { AlbumSongSort.songs(it.songs.visible(hidden)) } },
            playArtist = { playParent(it) { artistSongOrder(it, hidden) } },
            playGenre = { playParent(it) { it.songs.visible(hidden) } },
            playPlaylist = {
                val songs = it.songs.visible(hidden)
                if (songs.isEmpty()) app.showToast(context.getString(R.string.ak_b_playlist_empty))
                else {
                    if (songs.size == it.songs.size) playback.play(it) else playback.play(songs)
                    app.showToast(context.getString(R.string.ak_b_now_playing, it.name.raw))
                }
            },
            importPlaylist = {
                importTarget = null
                importLauncher.launch(m3uTypes)
            },
            createPlaylist = { app.drawer = DrawerTarget.NewOnly },
            songMenu = { app.songMenu = SongMenu(it, canSelect = true) },
        )

    val detailActions =
        DetailActions(
            playIn = playback::play,
            playAll = { songs, shuffle ->
                if (songs.isNotEmpty()) {
                    if (shuffle) playback.shuffle(songs) else playback.play(songs)
                }
            },
            playlistMenu = { app.playlistMenu = PlaylistMenu(it) },
            songMenu = { s, pl -> app.songMenu = SongMenu(s, pl) },
        )

    BackHandler(enabled = app.canGoBack) { app.back() }

    CompositionLocalProvider(
        LocalAppState provides app,
        LocalHidden provides hidden,
        LocalPlays provides plays,
        LocalPlaylistCovers provides playlistCovers,
    ) {
        Box(Modifier.fillMaxSize().background(Z.bg)) {
            // imePadding: the keyboard pushes the bottom filter and the mini player up together.
            Column(Modifier.fillMaxSize().imePadding()) {
                Box(Modifier.weight(1f).statusBarsPadding()) {
                    if (!configured && app.backStack.isEmpty()) {
                        SourceScreen(
                            state = sourceState,
                            indexingLabel = indexingLabel,
                            firstRun = true,
                            onMode = source::setMode,
                            onAddFolder = { uri -> source.addFolder(uri)?.let(app::showToast) },
                            onRemove = source::removeFolder,
                            onHidden = source::setWithHidden,
                            onPermissionGranted = source::permissionGranted,
                            onRescan = music::rescan,
                            onBack = null,
                        )
                    } else {
                        AnimatedContent(
                            targetState = app.route,
                            transitionSpec = {
                                if (app.forward) {
                                    (slideInHorizontally(tween(320)) { it / 3 } +
                                        fadeIn(tween(220))) togetherWith fadeOut(tween(160))
                                } else {
                                    fadeIn(tween(220)) togetherWith
                                        (slideOutHorizontally(tween(260)) { it / 3 } +
                                            fadeOut(tween(200)))
                                }
                            },
                            label = "route",
                        ) { route ->
                            RouteContent(
                                route = route,
                                snapshot = snapshot,
                                filtered = filtered,
                                query = query,
                                onQuery = library::setQuery,
                                currentSong = song,
                                indexingLabel = indexingLabel,
                                homeActions = homeActions,
                                detailActions = detailActions,
                                sourceContent = {
                                    SourceScreen(
                                        state = sourceState,
                                        indexingLabel = indexingLabel,
                                        firstRun = false,
                                        onMode = source::setMode,
                                        onAddFolder = { uri ->
                                            source.addFolder(uri)?.let(app::showToast)
                                        },
                                        onRemove = source::removeFolder,
                                        onHidden = source::setWithHidden,
                                        onPermissionGranted = source::permissionGranted,
                                        onRescan = music::rescan,
                                        onBack = { app.pop() },
                                        onRefresh = music::refresh,
                                        prefs = {
                                            PrefsSection(
                                                state = libraryPrefsState,
                                                onSorting = libraryPrefs::setIntelligentSorting,
                                                onCoverMode = {
                                                    if (libraryPrefs.setCoverMode(it))
                                                        music.rescan()
                                                },
                                            )
                                        },
                                        hidden = hiddenEntries,
                                        onRestoreHidden = library::restoreHidden,
                                        onRestoreAllHidden = library::restoreAllHidden,
                                    )
                                },
                            )
                        }
                    }

                    // The tag form has its own buttons where the bar would sit.
                    if (app.batchMode && app.route !is Route.EditTags) {
                        Box(Modifier.align(Alignment.BottomCenter)) {
                            BatchBar(
                                app.selected,
                                onCancel = app::exitBatch,
                                onTags = { app.push(Route.EditTags(app.selected.toList())) },
                                onSave = {
                                    app.openDrawerFor(
                                        app.selected.toList(),
                                        context.plural(
                                            R.plurals.ak_b_tracks_selected,
                                            app.selected.size,
                                        ),
                                    )
                                },
                                onQueue = {
                                    playback.addToQueue(app.selected.toList())
                                    app.showToast(
                                        context.getString(
                                            R.string.ak_b_added_to_queue_count,
                                            formatCount(app.selected.size),
                                        ),
                                    )
                                    app.exitBatch()
                                },
                            )
                        }
                    }
                }
                if (!nowPlayingCovers) {
                    MiniPlayer(
                        player,
                        playerActions,
                        onOpen = { app.nowPlayingOpen = true },
                        onAdd = {
                            song?.let { s ->
                                app.openDrawerFor(s, s.fullLabel(context))
                            }
                        },
                    )
                }
            }

            // Fullscreen now playing (slides up)
            AnimatedVisibility(
                visibleState = nowPlayingState,
                enter = slideInVertically(tween(420)) { it },
                exit = slideOutVertically(tween(320)) { it },
            ) {
                NowPlayingScreen(
                    player,
                    playerActions,
                    onClose = { app.nowPlayingOpen = false },
                    onAdd = {
                        song?.let { s ->
                            app.openDrawerFor(s, s.fullLabel(context))
                        }
                    },
                    onQueue = { app.queueOpen = true },
                    onRadio = { song?.let(::startRadio) },
                    onQuickAdd = { song?.let(::quickAdd) ?: false },
                    onOpenAlbum = { song?.let { app.push(Route.AlbumDetail(it.album)) } },
                    onOpenArtist = {
                        song?.artists?.firstOrNull()?.let { app.push(Route.ArtistDetail(it)) }
                    },
                )
            }
            AnimatedVisibility(
                app.queueOpen,
                enter = slideInVertically(tween(380)) { it },
                exit = slideOutVertically(tween(280)) { it },
            ) {
                QueueScreen(player, playerActions, onClose = { app.queueOpen = false })
            }

            // Add-to-playlist drawer
            val drawer = app.drawer
            BottomDrawer(visible = drawer != null, onDismiss = { app.drawer = null }) {
                if (drawer != null) {
                    val songs = (drawer as? DrawerTarget.Songs)?.songs.orEmpty()
                    PlaylistDrawerContent(
                        target = drawer,
                        playlists = snapshot.playlists,
                        onAssign = { pl ->
                            UiPrefs.rememberQuickPlaylist(pl.uid.toString())
                            val fresh = songs.filterNot { pl.songs.contains(it) }
                            if (fresh.isEmpty()) {
                                app.showToast(
                                    context.getString(R.string.ak_b_already_in, pl.name.raw),
                                )
                            } else {
                                music.addToPlaylist(fresh, pl)
                                app.showToast(
                                    context.getString(
                                        R.string.ak_b_added_to_playlist_count,
                                        formatCount(fresh.size),
                                        pl.name.raw,
                                    ),
                                )
                            }
                            app.drawer = null
                            app.exitBatch()
                        },
                        onCreate = { name ->
                            UiPrefs.rememberCreatedPlaylist(
                                name,
                                snapshot.playlists
                                    .filter { it.name.raw == name }
                                    .mapTo(mutableSetOf()) { it.uid.toString() },
                            )
                            music.createPlaylist(name, songs)
                            app.showToast(
                                if (songs.isEmpty())
                                    context.getString(R.string.ak_b_playlist_created, name)
                                else
                                    context.getString(
                                        R.string.ak_b_playlist_created_with,
                                        name,
                                        context.plural(R.plurals.ak_tracks, songs.size),
                                    ),
                            )
                            app.drawer = null
                            app.exitBatch()
                        },
                        onClose = { app.drawer = null },
                    )
                }
            }

            // Playlist long-press menu
            val menu = app.playlistMenu
            BottomDrawer(visible = menu != null, onDismiss = { app.playlistMenu = null }) {
                if (menu != null) {
                    val pl =
                        snapshot.playlists.firstOrNull { it.uid == menu.playlist.uid }
                            ?: menu.playlist
                    PlaylistMenuContent(
                        pl,
                        hasCustomCover = playlistCovers.containsKey(PlaylistCovers.keyOf(pl.uid)),
                    ) { action ->
                        app.playlistMenu = null
                        when (action) {
                            PlaylistAction.Play -> homeActions.playPlaylist(pl)
                            PlaylistAction.Shuffle -> {
                                val songs = pl.songs.visible(hidden)
                                if (songs.isNotEmpty()) playback.shuffle(songs)
                            }
                            PlaylistAction.PlayNext -> {
                                playback.playNext(pl.songs.visible(hidden))
                                app.showToast(context.getString(R.string.ak_b_will_play_next))
                            }
                            PlaylistAction.Queue -> {
                                playback.addToQueue(pl.songs.visible(hidden))
                                app.showToast(context.getString(R.string.ak_b_added_to_queue))
                            }
                            is PlaylistAction.Rename -> music.renamePlaylist(pl, action.name)
                            is PlaylistAction.Export -> {
                                pendingExport = pl to ExportConfig(action.absolute, action.windows)
                                exportLauncher.launch(fileNameFor(pl.name.raw))
                            }
                            PlaylistAction.ImportInto -> {
                                importTarget = pl
                                importLauncher.launch(m3uTypes)
                            }
                            PlaylistAction.ChangeCover -> {
                                coverTarget = pl
                                coverLauncher.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly,
                                    ),
                                )
                            }
                            PlaylistAction.RemoveCover -> library.clearPlaylistCover(pl)
                            PlaylistAction.Delete -> {
                                library.clearPlaylistCover(pl)
                                if (UiPrefs.quickPlaylist == pl.uid.toString())
                                    UiPrefs.rememberQuickPlaylist(null)
                                music.deletePlaylist(pl, rude = true)
                                if ((app.route as? Route.PlaylistDetail)?.playlist?.uid == pl.uid)
                                    app.pop()
                            }
                        }
                    }
                }
            }

            // Song long-press menu
            val songMenu = app.songMenu
            BottomDrawer(visible = songMenu != null, onDismiss = { app.songMenu = null }) {
                if (songMenu != null) {
                    SongMenuContent(songMenu) { action ->
                        app.songMenu = null
                        val s = songMenu.song
                        when (action) {
                            SongAction.PlayNext -> {
                                playback.playNext(s)
                                app.showToast(context.getString(R.string.ak_b_will_play_next))
                            }
                            SongAction.Queue -> {
                                playback.addToQueue(s)
                                app.showToast(context.getString(R.string.ak_b_added_to_queue))
                            }
                            SongAction.Radio -> startRadio(s)
                            SongAction.AddToPlaylist ->
                                app.openDrawerFor(
                                    s,
                                    s.fullLabel(context),
                                )
                            SongAction.RemoveFromPlaylist ->
                                songMenu.playlist?.let { app.removeRequest = RemoveRequest(it, s) }
                            SongAction.Select -> app.startBatchWith(s)
                            SongAction.GoToAlbum -> app.push(Route.AlbumDetail(s.album))
                            is SongAction.GoToArtist -> app.push(Route.ArtistDetail(action.artist))
                            SongAction.Edit -> app.push(Route.EditTags(listOf(s)))
                            SongAction.Hide -> {
                                library.hide(s)
                                val uid = s.uid.toString()
                                app.showToast(
                                    context.getString(R.string.ak_b_removed_from_library),
                                    context.getString(R.string.ak_b_undo),
                                ) {
                                    library.hiddenEntries.value
                                        .lastOrNull { it.uid == uid }
                                        ?.let(library::restoreHidden)
                                }
                            }
                            SongAction.Delete -> deleteSong(s)
                        }
                    }
                }
            }

            // "Remove from playlist" confirmation
            val removal = app.removeRequest
            BottomDrawer(visible = removal != null, onDismiss = { app.removeRequest = null }) {
                if (removal != null) {
                    val pl =
                        snapshot.playlists.firstOrNull { it.uid == removal.playlist.uid }
                            ?: removal.playlist
                    RemoveFromPlaylistContent(
                        song = removal.song,
                        playlist = pl,
                        onCancel = { app.removeRequest = null },
                        onConfirm = {
                            app.removeRequest = null
                            val before = pl.songs
                            library.removeFromPlaylist(pl, removal.song)
                            app.showToast(
                                context.getString(R.string.ak_b_removed_from, pl.name.raw),
                                context.getString(R.string.ak_b_undo),
                            ) {
                                library.restorePlaylist(pl, before)
                            }
                        },
                    )
                }
            }

            ToastHost(
                app.toast,
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 48.dp),
            )
        }
    }
}

@Composable
private fun RouteContent(
    route: Route?,
    snapshot: LibrarySnapshot,
    filtered: FilteredLibrary,
    query: String,
    onQuery: (String) -> Unit,
    currentSong: Song?,
    indexingLabel: String?,
    homeActions: HomeActions,
    detailActions: DetailActions,
    sourceContent: @Composable () -> Unit,
) {
    val app = LocalAppState.current
    // Always resolve items against the latest library so edits (e.g. playlist changes) show up.
    when (route) {
        null ->
            HomeScreen(snapshot, filtered, query, onQuery, currentSong, indexingLabel, homeActions)
        is Route.AlbumDetail -> {
            val album = snapshot.albums.firstOrNull { it.uid == route.album.uid } ?: route.album
            AlbumDetail(album, currentSong, detailActions)
        }
        is Route.ArtistDetail -> {
            val artist = snapshot.artists.firstOrNull { it.uid == route.artist.uid } ?: route.artist
            ArtistDetail(
                artist,
                currentSong,
                detailActions,
                onAlbum = { app.push(Route.AlbumDetail(it)) },
            )
        }
        is Route.PlaylistDetail -> {
            val pl =
                snapshot.playlists.firstOrNull { it.uid == route.playlist.uid } ?: route.playlist
            PlaylistDetail(pl, currentSong, detailActions)
        }
        is Route.GenreDetail -> {
            val genre = snapshot.genres.firstOrNull { it.uid == route.genre.uid } ?: route.genre
            GenreDetail(
                genre,
                currentSong,
                detailActions,
                onArtist = { app.push(Route.ArtistDetail(it)) },
            )
        }
        is Route.FolderDetail -> {
            val folder = snapshot.folders.firstOrNull { it.key == route.folderKey }
            if (folder != null) FolderDetail(folder, currentSong, detailActions)
            else EmptyState(stringResource(R.string.ak_b_folder_not_found))
        }
        Route.Settings -> sourceContent()
        is Route.EditTags -> {
            // Picks up the library's current version of each song (it changes after a save).
            val byUid = remember(snapshot.songs) { snapshot.songs.associateBy { it.uid } }
            TagEditScreen(route.songs.map { byUid[it.uid] ?: it }, onClose = { app.pop() })
        }
    }
}

private fun fileNameFor(name: String): String {
    val slug = name.foldAccents().replace(Regex("[^a-z0-9]+"), "_").trim('_')
    return "${slug.ifEmpty { "playlist" }}.m3u"
}

private fun indexingLabel(context: Context, state: IndexingState?): String? =
    when (state) {
        // A quiet load re-checks a library already on screen: nothing to report.
        is IndexingState.Indexing if state.quiet -> null
        is IndexingState.Indexing ->
            when (val p = state.progress) {
                is IndexingProgress.Songs ->
                    context.getString(
                        R.string.ak_b_indexing_progress,
                        formatCount(p.loaded),
                        formatCount(p.explored),
                    )
                else -> context.getString(R.string.ak_b_indexing_building)
            }
        is IndexingState.Completed ->
            state.error?.let {
                context.getString(R.string.ak_b_index_error, it.javaClass.simpleName)
            }
        null -> null
    }

/** Messages for actions that already show their own, more specific toast return null. */
private fun messageText(context: Context, m: PlaylistMessage): String? =
    when (m) {
        PlaylistMessage.NewPlaylistSuccess -> null
        PlaylistMessage.ImportSuccess -> R.string.ak_b_playlist_imported
        PlaylistMessage.ImportFailed -> R.string.ak_b_import_failed
        PlaylistMessage.RenameSuccess -> R.string.ak_b_playlist_renamed
        PlaylistMessage.DeleteSuccess -> R.string.ak_b_playlist_deleted
        PlaylistMessage.AddSuccess -> null
        PlaylistMessage.ExportSuccess -> R.string.ak_b_playlist_exported
        PlaylistMessage.ExportFailed -> R.string.ak_b_export_failed
    }?.let { context.getString(it) }
