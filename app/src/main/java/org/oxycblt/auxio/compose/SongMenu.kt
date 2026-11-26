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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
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
        style = sans(18, Z.White, FontWeight.Light),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        "${song.artistLabel(context)} • ${song.techShort()}",
        style = mono(11, Z.Zinc500),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
    )

    Column(Modifier.verticalScroll(rememberScrollState())) {
        when (mode) {
            "menu" -> {
                MenuItem("tocar em seguida") { onAction(SongAction.PlayNext) }
                MenuItem("adicionar à fila") { onAction(SongAction.Queue) }
                MenuItem("adicionar à playlist") { onAction(SongAction.AddToPlaylist) }
                if (menu.playlist != null) {
                    MenuItem("remover desta playlist", color = Z.Amber) {
                        onAction(SongAction.RemoveFromPlaylist)
                    }
                }
                if (menu.canSelect) MenuItem("selecionar várias") { onAction(SongAction.Select) }
                MenuDivider()
                MenuItem("ir para o álbum") { onAction(SongAction.GoToAlbum) }
                song.artists.forEach { artist ->
                    MenuItem(
                        if (song.artists.size == 1) "ir para o artista"
                        else "artista: ${artist.label(context)}",
                    ) {
                        onAction(SongAction.GoToArtist(artist))
                    }
                }
                MenuDivider()
                MenuItem("detalhes") { mode = "details" }
                MenuItem("editar tags") { onAction(SongAction.Edit) }
                MenuItem("remover da biblioteca") { mode = "hide" }
                MenuItem("apagar arquivo", color = Z.DangerText) { mode = "delete" }
            }
            "details" -> {
                SongDetails(song)
                Text(
                    "[voltar]",
                    style = mono(12, Z.Zinc400),
                    modifier =
                        Modifier.padding(top = 14.dp).clickable { mode = "menu" }.padding(4.dp),
                )
            }
            "hide" -> {
                Text(
                    "Esconder esta faixa do app? O arquivo continua no aparelho e você pode trazê-la de volta em configurações > ocultas.",
                    style = sans(14, Z.Zinc300),
                )
                ConfirmRow("remover", onCancel = { mode = "menu" }) { onAction(SongAction.Hide) }
            }
            "delete" -> {
                Text(
                    "Apagar o arquivo do aparelho? Isso não pode ser desfeito.",
                    style = sans(14, Z.Zinc300),
                )
                Text(
                    song.path.resolve(context),
                    style = mono(11, Z.Zinc500),
                    modifier = Modifier.padding(top = 8.dp),
                )
                ConfirmRow("apagar", danger = true, onCancel = { mode = "menu" }) {
                    onAction(SongAction.Delete)
                }
            }
        }
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        color = Z.Zinc900,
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
            "título" to song.label(context),
            "artista" to song.artistLabel(context),
            "álbum" to song.album.label(context),
            "artista do álbum" to song.album.artistLabel(context),
            "gênero" to song.genres.resolveNames(context).takeIf { song.genres.isNotEmpty() },
            "faixa" to song.track?.toString(),
            "disco" to
                song.disc?.let { d ->
                    listOfNotNull(d.number.toString(), d.name).joinToString(" — ")
                },
            "data" to song.date?.resolve(context),
            "duração" to formatTime(song.durationMs),
            "formato" to song.format.resolve(context),
            "qualidade" to song.techBadge(),
            "tamanho" to Formatter.formatFileSize(context, song.size),
            "replaygain faixa" to db(song.replayGainAdjustment.track),
            "replaygain álbum" to db(song.replayGainAdjustment.album),
            "execuções" to plural(stat?.count ?: 0, "vez", "vezes"),
            "última vez" to stat?.lastPlayedMs?.let { dateFormat.format(Date(it)) },
            "adicionada" to song.addedMs.takeIf { it > 0 }?.let { dateFormat.format(Date(it)) },
            "modificada" to song.modifiedMs.takeIf { it > 0 }?.let { dateFormat.format(Date(it)) },
            "caminho" to song.path.resolve(context),
            "uid" to song.uid.toString(),
        )

    rows.forEach { (label, value) ->
        if (value.isNullOrBlank()) return@forEach
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
            Text(label, style = mono(11, Z.Zinc500), modifier = Modifier.width(118.dp))
            Text(value, style = mono(12, Z.Zinc200), modifier = Modifier.weight(1f))
        }
    }
}
