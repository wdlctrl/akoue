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

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.format.Formatter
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.auxio.music.resolve
import org.oxycblt.auxio.music.resolveNames
import org.oxycblt.auxio.stats.PlayStat
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song
import timber.log.Timber as L

// ---------------------------------------------------------------------------------------------
// "Remover da biblioteca": songs hidden from the app without touching the file
// ---------------------------------------------------------------------------------------------

/**
 * Songs the user removed from the library. Matched by UID or by path, so a song stays hidden even
 * if its tags (and therefore its UID) change.
 */
@Singleton
class HiddenSongs @Inject constructor(@ApplicationContext private val context: Context) {
    data class Entry(val uid: String, val path: String, val title: String, val artist: String)

    private val prefs = context.getSharedPreferences("hidden_songs", Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<Entry>> = _entries

    fun isHidden(song: Song, entries: List<Entry> = _entries.value): Boolean {
        if (entries.isEmpty()) return false
        val uid = song.uid.toString()
        val path = song.path.resolve(context)
        return entries.any { it.uid == uid || it.path == path }
    }

    fun hide(song: Song) {
        if (isHidden(song)) return
        val entry =
            Entry(
                song.uid.toString(),
                song.path.resolve(context),
                song.name.resolve(context),
                song.artists.resolveNames(context),
            )
        save(_entries.value + entry)
    }

    fun restore(entry: Entry) = save(_entries.value - entry)

    fun restoreAll() = save(emptyList())

    private fun save(list: List<Entry>) {
        val json = JSONArray()
        list.forEach {
            json.put(
                JSONObject()
                    .put("uid", it.uid)
                    .put("path", it.path)
                    .put("title", it.title)
                    .put("artist", it.artist),
            )
        }
        prefs.edit().putString(KEY, json.toString()).apply()
        _entries.value = list
    }

    private fun load(): List<Entry> =
        try {
            val json = JSONArray(prefs.getString(KEY, "[]"))
            (0 until json.length()).map {
                val o = json.getJSONObject(it)
                Entry(o.getString("uid"), o.getString("path"), o.optString("title"), o.optString("artist"))
            }
        } catch (e: Exception) {
            L.e(e, "Unable to read hidden songs")
            emptyList()
        }

    private companion object {
        const val KEY = "entries"
    }
}

/** Play counts of the visible library. */
val LocalPlays = compositionLocalOf<Map<Song, PlayStat>> { emptyMap() }

/** Songs currently hidden from the library, for filtering detail lists and counts. */
val LocalHidden = compositionLocalOf<Set<Song>> { emptySet() }

/** Drop hidden songs from [this], keeping order. */
fun Collection<Song>.visible(hidden: Set<Song>): List<Song> =
    if (hidden.isEmpty()) toList() else filterNot { it in hidden }

// ---------------------------------------------------------------------------------------------
// Deleting the actual file
// ---------------------------------------------------------------------------------------------

sealed interface DeleteResult {
    data object Done : DeleteResult

    /** The system has to ask the user first. If [retry], call [SongDeleter.delete] again after. */
    data class NeedsConsent(val sender: IntentSender, val retry: Boolean) : DeleteResult

    data class Failed(val reason: String) : DeleteResult
}

object SongDeleter {
    fun delete(context: Context, song: Song): DeleteResult {
        val resolver = context.contentResolver
        val uri = song.uri
        return try {
            when {
                uri.authority == MediaStore.AUTHORITY ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        DeleteResult.NeedsConsent(
                            MediaStore.createDeleteRequest(resolver, listOf(uri)).intentSender,
                            retry = false,
                        )
                    } else if (resolver.delete(uri, null, null) > 0) {
                        DeleteResult.Done
                    } else {
                        DeleteResult.Failed("o Android não apagou o arquivo")
                    }
                DocumentsContract.isDocumentUri(context, uri) ->
                    if (DocumentsContract.deleteDocument(resolver, uri)) DeleteResult.Done
                    else DeleteResult.Failed("o Android não apagou o arquivo")
                else -> DeleteResult.Failed("local do arquivo não suportado")
            }
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                DeleteResult.NeedsConsent(e.userAction.actionIntent.intentSender, retry = true)
            } else {
                L.e(e, "No permission to delete $uri")
                DeleteResult.Failed("sem permissão para apagar")
            }
        } catch (e: Exception) {
            L.e(e, "Unable to delete $uri")
            DeleteResult.Failed("erro ao apagar")
        }
    }
}

// ---------------------------------------------------------------------------------------------
// The long-press menu
// ---------------------------------------------------------------------------------------------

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

    Text(song.label(context), style = sans(18, Z.White, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    MenuItem("remover desta playlist", color = Z.Amber) { onAction(SongAction.RemoveFromPlaylist) }
                }
                if (menu.canSelect) MenuItem("selecionar várias") { onAction(SongAction.Select) }
                MenuDivider()
                MenuItem("ir para o álbum") { onAction(SongAction.GoToAlbum) }
                song.artists.forEach { artist ->
                    MenuItem(if (song.artists.size == 1) "ir para o artista" else "artista: ${artist.label(context)}") {
                        onAction(SongAction.GoToArtist(artist))
                    }
                }
                MenuDivider()
                MenuItem("detalhes") { mode = "details" }
                MenuItem("editar tags") { onAction(SongAction.Edit) }
                MenuItem("remover da biblioteca") { mode = "hide" }
                MenuItem("apagar arquivo", color = Color(0xFFF87171)) { mode = "delete" }
            }
            "details" -> {
                SongDetails(song)
                Text(
                    "[voltar]",
                    style = mono(12, Z.Zinc400),
                    modifier = Modifier.padding(top = 14.dp).combinedClickableCompat { mode = "menu" }.padding(4.dp),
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
                ConfirmRow("apagar", danger = true, onCancel = { mode = "menu" }) { onAction(SongAction.Delete) }
            }
        }
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(color = Z.Zinc900, thickness = 1.dp, modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun SongDetails(song: Song) {
    val context = LocalContext.current
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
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
            "disco" to song.disc?.let { d -> listOfNotNull(d.number.toString(), d.name).joinToString(" — ") },
            "data" to song.date?.resolve(context),
            "duração" to formatTime(song.durationMs),
            "formato" to song.format.resolve(context),
            "qualidade" to song.techBadge(),
            "tamanho" to Formatter.formatFileSize(context, song.size),
            "replaygain faixa" to db(song.replayGainAdjustment.track),
            "replaygain álbum" to db(song.replayGainAdjustment.album),
            "execuções" to (stat?.count ?: 0).let { if (it == 1) "1 vez" else "$it vezes" },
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
