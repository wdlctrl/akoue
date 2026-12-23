/*
 * Copyright (c) 2026 wdlctrl
 * SongMenu.kt is part of akoue, a fork of Auxio.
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

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.auxio.music.resolve
import org.oxycblt.auxio.music.resolveNames
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song

// The long-press menu

/** Long-press menu target. [playlist] is set when opened from inside that playlist. */
data class SongMenu(val song: Song, val playlist: Playlist? = null, val canSelect: Boolean = false)

sealed interface SongAction {
    data object PlayNext : SongAction

    data object Queue : SongAction

    data object Radio : SongAction

    data object AddToPlaylist : SongAction

    data object GoToAlbum : SongAction

    data class GoToArtist(val artist: Artist) : SongAction

    data object Edit : SongAction

    data object Hide : SongAction

    data object Delete : SongAction

    data object RemoveFromPlaylist : SongAction

    data object Select : SongAction
}

@Composable
fun SongMenuContent(menu: SongMenu, onAction: (SongAction) -> Unit) {
    val context = LocalContext.current
    val song = menu.song
    var mode by remember(menu) { mutableStateOf("menu") }

    Text(
        song.label(context),
        style = sans(18, Z.fg, FontWeight.Light),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        "${song.artistLabel(context)} • ${song.techShort()}",
        style = mono(11, Z.muted),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
    )

    Column(Modifier.verticalScroll(rememberScrollState())) {
        when (mode) {
            "menu" -> {
                MenuItem(stringResource(R.string.ak_a_play_next)) { onAction(SongAction.PlayNext) }
                MenuItem(stringResource(R.string.ak_a_add_to_queue)) { onAction(SongAction.Queue) }
                MenuItem(stringResource(R.string.ak_a_radio)) { onAction(SongAction.Radio) }
                MenuItem(stringResource(R.string.ak_a_add_to_playlist)) {
                    onAction(SongAction.AddToPlaylist)
                }
                if (menu.playlist != null) {
                    MenuItem(
                        stringResource(R.string.ak_a_remove_from_this_playlist),
                        color = Z.warn,
                    ) {
                        onAction(SongAction.RemoveFromPlaylist)
                    }
                }
                if (menu.canSelect)
                    MenuItem(stringResource(R.string.ak_a_select_many)) {
                        onAction(SongAction.Select)
                    }
                MenuDivider()
                MenuItem(stringResource(R.string.ak_a_go_to_album)) {
                    onAction(SongAction.GoToAlbum)
                }
                song.artists.forEach { artist ->
                    MenuItem(
                        if (song.artists.size == 1) stringResource(R.string.ak_a_go_to_artist)
                        else stringResource(R.string.ak_a_artist_named, artist.label(context)),
                    ) {
                        onAction(SongAction.GoToArtist(artist))
                    }
                }
                MenuDivider()
                MenuItem(stringResource(R.string.ak_a_details)) { mode = "details" }
                MenuItem(stringResource(R.string.ak_a_edit_tags)) { onAction(SongAction.Edit) }
                MenuItem(stringResource(R.string.ak_a_remove_from_library)) { mode = "hide" }
                MenuItem(stringResource(R.string.ak_a_delete_file), color = Z.dangerText) {
                    mode = "delete"
                }
            }
            "details" -> {
                SongDetails(song)
                Text(
                    stringResource(R.string.ak_a_back),
                    style = mono(12, Z.secondary),
                    modifier =
                        Modifier.padding(top = 14.dp).clickable { mode = "menu" }.padding(4.dp),
                )
            }
            "hide" -> {
                Text(
                    stringResource(R.string.ak_a_hide_confirm),
                    style = sans(14, Z.body),
                )
                ConfirmRow(stringResource(R.string.ak_a_remove), onCancel = { mode = "menu" }) {
                    onAction(SongAction.Hide)
                }
            }
            "delete" -> {
                Text(
                    stringResource(R.string.ak_a_delete_confirm),
                    style = sans(14, Z.body),
                )
                Text(
                    song.path.resolve(context),
                    style = mono(11, Z.muted),
                    modifier = Modifier.padding(top = 8.dp),
                )
                ConfirmRow(
                    stringResource(R.string.ak_a_delete),
                    danger = true,
                    onCancel = { mode = "menu" },
                ) {
                    onAction(SongAction.Delete)
                }
            }
        }
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        color = Z.fill,
        thickness = 1.dp,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun SongDetails(song: Song) {
    val context = LocalContext.current
    val dateFormat = remember {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    }
    val stat = LocalPlays.current[song]
    fun db(v: Float?) = v?.let { "%+.2f dB".format(it) }

    val rows =
        listOf(
            stringResource(R.string.ak_a_detail_title) to song.label(context),
            stringResource(R.string.ak_a_detail_artist) to song.artistLabel(context),
            stringResource(R.string.ak_a_detail_album) to song.album.label(context),
            stringResource(R.string.ak_a_detail_album_artist) to song.album.artistLabel(context),
            stringResource(R.string.ak_a_detail_genre) to
                song.genres.resolveNames(context).takeIf { song.genres.isNotEmpty() },
            stringResource(R.string.ak_a_detail_track) to song.track?.toString(),
            stringResource(R.string.ak_a_detail_disc) to
                song.disc?.let { d ->
                    listOfNotNull(d.number.toString(), d.name).joinToString(" — ")
                },
            stringResource(R.string.ak_a_detail_date) to song.date?.resolve(context),
            stringResource(R.string.ak_a_detail_duration) to formatTime(song.durationMs),
            stringResource(R.string.ak_a_detail_format) to song.format.resolve(context),
            stringResource(R.string.ak_a_detail_quality) to song.techBadge(),
            stringResource(R.string.ak_a_detail_size) to
                Formatter.formatFileSize(context, song.size),
            stringResource(R.string.ak_a_detail_rg_track) to db(song.replayGainAdjustment.track),
            stringResource(R.string.ak_a_detail_rg_album) to db(song.replayGainAdjustment.album),
            stringResource(R.string.ak_a_detail_plays) to
                plural(R.plurals.ak_times, stat?.count ?: 0),
            stringResource(R.string.ak_a_detail_last_played) to
                stat?.lastPlayedMs?.let { dateFormat.format(Date(it)) },
            stringResource(R.string.ak_a_detail_added) to
                song.addedMs.takeIf { it > 0 }?.let { dateFormat.format(Date(it)) },
            stringResource(R.string.ak_a_detail_modified) to
                song.modifiedMs.takeIf { it > 0 }?.let { dateFormat.format(Date(it)) },
            stringResource(R.string.ak_a_detail_path) to song.path.resolve(context),
            "uid" to song.uid.toString(),
        )

    rows.forEach { (label, value) ->
        if (value.isNullOrBlank()) return@forEach
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
            Text(label, style = mono(11, Z.muted), modifier = Modifier.width(118.dp))
            Text(value, style = mono(12, Z.soft), modifier = Modifier.weight(1f))
        }
    }
}
