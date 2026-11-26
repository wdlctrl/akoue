/*
 * Copyright (c) 2026 wdlctrl
 * Sheets.kt is part of akoue, a fork of Auxio.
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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song

/**
 * Generic bottom drawer: dimmed backdrop + rounded sheet sliding from the bottom, like the
 * prototype's playlist drawer.
 */
@Composable
fun BottomDrawer(visible: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(250)), exit = fadeOut(tween(200))) {
        Box(
            Modifier.fillMaxSize()
                .background(Color(0xC7000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val maxSheet = maxHeight * 0.8f
        AnimatedVisibility(
            visible,
            enter = slideInVertically(tween(320)) { it },
            exit = slideOutVertically(tween(240)) { it },
        ) {
            val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = maxSheet)
                    .background(Z.Sheet, shape)
                    .border(1.dp, Color(0xFF26262A), shape)
                    // swallow clicks so they don't hit the backdrop
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally)
                        .padding(bottom = 16.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .background(Z.Zinc700, RoundedCornerShape(2.dp)),
                )
                content()
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Add-to-playlist drawer (1 tap add, inline create)
// ---------------------------------------------------------------------------------------------

@Composable
fun PlaylistDrawerContent(
    target: DrawerTarget,
    playlists: List<Playlist>,
    onAssign: (Playlist) -> Unit,
    onCreate: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val songs = (target as? DrawerTarget.Songs)?.songs.orEmpty()

    LaunchedEffect(target) { if (target is DrawerTarget.NewOnly) focus.requestFocus() }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                if (target is DrawerTarget.NewOnly) "Nova playlist" else "Adicionar à playlist",
                style = sans(14, Z.White, FontWeight.Medium),
            )
            Text(
                when (target) {
                    is DrawerTarget.Songs -> target.subtitle
                    DrawerTarget.NewOnly -> "criar playlist vazia"
                },
                style = mono(12, Z.Zinc400),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Text("[fechar]", style = mono(12, Z.Zinc500), modifier = Modifier.combinedClickableCompat(onClose).padding(4.dp))
    }

    Row(Modifier.padding(top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            Modifier.weight(1f)
                .background(Z.Zinc950, shape)
                .border(1.dp, Z.Zinc800, shape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            if (name.isEmpty()) {
                Text("+ nova playlist (ex: Foco Noturno)...", style = mono(12, Z.Zinc600), maxLines = 1)
            }
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = mono(12, Z.White),
                cursorBrush = SolidColor(Z.GreenLight),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onCreate(name.trim()) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "criar",
            style = mono(12, Z.Bg, FontWeight.Medium),
            modifier =
                Modifier.background(Z.White, shape)
                    .combinedClickableCompat { if (name.isNotBlank()) onCreate(name.trim()) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
        )
    }

    if (target is DrawerTarget.Songs) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(playlists, key = { it.uid.toString() }) { pl ->
                val already = songs.size == 1 && pl.songs.contains(songs[0])
                val shape = RoundedCornerShape(12.dp)
                Row(
                    Modifier.fillMaxWidth()
                        .background(Z.Zinc900.copy(alpha = 0.7f), shape)
                        .border(1.dp, Z.Zinc800.copy(alpha = 0.8f), shape)
                        .combinedClickableCompat { onAssign(pl) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(pl.label(context), style = sans(14, Z.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(plural(pl.songs.size, "faixa", "faixas"), style = mono(11, Z.Zinc500))
                    }
                    Text(
                        if (already) "[salva ✓]" else "+ add",
                        style = mono(12, if (already) Z.GreenLight else Z.Zinc400),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Playlist actions (long press on a playlist)
// ---------------------------------------------------------------------------------------------

sealed interface PlaylistAction {
    data object Play : PlaylistAction

    data object Shuffle : PlaylistAction

    data object PlayNext : PlaylistAction

    data object Queue : PlaylistAction

    data class Rename(val name: String) : PlaylistAction

    data class Export(val absolute: Boolean, val windows: Boolean) : PlaylistAction

    data object ImportInto : PlaylistAction

    data object Delete : PlaylistAction
}

@Composable
fun PlaylistMenuContent(playlist: Playlist, onAction: (PlaylistAction) -> Unit) {
    val context = LocalContext.current
    var mode by remember(playlist) { mutableStateOf("menu") }
    var name by remember(playlist) { mutableStateOf(playlist.label(context)) }
    var absolute by remember { mutableStateOf(false) }
    var windows by remember { mutableStateOf(false) }

    Text(playlist.label(context), style = sans(18, Z.White, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(
        "${plural(playlist.songs.size, "faixa", "faixas")} • ${formatTime(playlist.durationMs)}",
        style = mono(11, Z.Zinc500),
        modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
    )

    when (mode) {
        "menu" ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MenuItem("tocar") { onAction(PlaylistAction.Play) }
                MenuItem("tocar aleatório") { onAction(PlaylistAction.Shuffle) }
                MenuItem("tocar em seguida") { onAction(PlaylistAction.PlayNext) }
                MenuItem("adicionar à fila") { onAction(PlaylistAction.Queue) }
                MenuItem("renomear") { mode = "rename" }
                MenuItem("exportar .m3u") { mode = "export" }
                MenuItem("substituir por .m3u importado") { onAction(PlaylistAction.ImportInto) }
                MenuItem("excluir", color = Color(0xFFF87171)) { mode = "delete" }
            }
        "rename" -> {
            val shape = RoundedCornerShape(12.dp)
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = mono(13, Z.White),
                cursorBrush = SolidColor(Z.GreenLight),
                modifier =
                    Modifier.fillMaxWidth()
                        .background(Z.Zinc950, shape)
                        .border(1.dp, Z.Green, shape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
            )
            ConfirmRow("salvar", enabled = name.isNotBlank(), onCancel = { mode = "menu" }) {
                onAction(PlaylistAction.Rename(name.trim()))
            }
        }
        "export" -> {
            ToggleLine("caminhos absolutos", absolute) { absolute = it }
            ToggleLine("caminhos estilo Windows (\\)", windows) { windows = it }
            ConfirmRow("escolher destino", onCancel = { mode = "menu" }) {
                onAction(PlaylistAction.Export(absolute, windows))
            }
        }
        "delete" -> {
            Text(
                "Excluir \"${playlist.label(context)}\"? As músicas não são apagadas.",
                style = sans(14, Z.Zinc300),
            )
            ConfirmRow("excluir", danger = true, onCancel = { mode = "menu" }) {
                onAction(PlaylistAction.Delete)
            }
        }
    }
}

@Composable
fun MenuItem(text: String, color: Color = Z.Zinc100, onClick: () -> Unit) {
    Text(
        text,
        style = sans(15, color),
        modifier =
            Modifier.fillMaxWidth()
                .combinedClickableCompat(onClick)
                .padding(vertical = 12.dp, horizontal = 4.dp),
    )
}

@Composable
fun ToggleLine(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickableCompat { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(checked)
        Text(text, style = sans(14, Z.Zinc200), modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
fun ConfirmRow(
    label: String,
    enabled: Boolean = true,
    danger: Boolean = false,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("cancelar", style = mono(12, Z.Zinc400), modifier = Modifier.combinedClickableCompat(onCancel).padding(12.dp))
        Text(
            label,
            style = mono(12, if (danger) Z.White else Z.Bg, FontWeight.Medium),
            modifier =
                Modifier.background(
                        when {
                            !enabled -> Z.Zinc700
                            danger -> Color(0xFFDC2626)
                            else -> Z.Green
                        },
                        RoundedCornerShape(12.dp),
                    )
                    .combinedClickableCompat { if (enabled) onConfirm() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Remove-from-playlist confirmation
// ---------------------------------------------------------------------------------------------

@Composable
fun RemoveFromPlaylistContent(song: Song, playlist: Playlist, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val context = LocalContext.current
    val occurrences = playlist.songs.count { it == song }
    Text("Remover da playlist", style = sans(14, Z.White, FontWeight.Medium))
    Text(
        "${song.label(context)} — ${song.artistLabel(context)}",
        style = mono(12, Z.Zinc400),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
    )
    Text(
        buildString {
            append("Remover de \"${playlist.label(context)}\"")
            if (occurrences > 1) append(" (aparece $occurrences vezes)")
            append("? O arquivo não é apagado.")
        },
        style = sans(14, Z.Zinc300),
    )
    ConfirmRow("remover", danger = true, onCancel = onCancel, onConfirm = onConfirm)
}

// ---------------------------------------------------------------------------------------------
// Batch curation floating bar
// ---------------------------------------------------------------------------------------------

@Composable
fun BatchBar(selected: List<Song>, onCancel: () -> Unit, onSave: () -> Unit, onQueue: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val n = selected.size
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            .fillMaxWidth()
            .background(Z.Zinc900, shape)
            .border(1.dp, Z.Zinc700, shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "$n faixa${if (n == 1) "" else "s"} selecionada${if (n == 1) "" else "s"}",
                style = sans(12, Z.White, FontWeight.Medium),
            )
            Text("curadoria rápida", style = mono(11, Z.Zinc400))
        }
        Text("cancelar", style = mono(12, Z.Zinc400), modifier = Modifier.combinedClickableCompat(onCancel).padding(8.dp))
        Text("fila", style = mono(12, if (n > 0) Z.Zinc200 else Z.Zinc600), modifier = Modifier.combinedClickableCompat { if (n > 0) onQueue() }.padding(8.dp))
        Text(
            "+ salvar em playlist",
            style = sans(12, Color.Black, FontWeight.Medium),
            modifier =
                Modifier.background(if (n > 0) Z.Green else Z.Green.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .combinedClickableCompat { if (n > 0) onSave() }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Toast
// ---------------------------------------------------------------------------------------------

@Composable
fun ToastHost(toast: Toast?, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf<Toast?>(null) }
    LaunchedEffect(toast) {
        if (toast != null) {
            visible = toast
            // Give the user time to reach an action like "desfazer".
            kotlinx.coroutines.delay(if (toast.action != null) 4500 else 2200)
            if (visible == toast) visible = null
        }
    }
    // Keep the last toast around during the fade out.
    var last by remember { mutableStateOf<Toast?>(null) }
    if (visible != null) last = visible
    AnimatedVisibility(visible != null, modifier = modifier, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        val shown = last
        val shape = RoundedCornerShape(50)
        Row(
            Modifier.padding(horizontal = 16.dp)
                .background(Z.Zinc900.copy(alpha = 0.95f), shape)
                .border(1.dp, Z.Zinc700, shape)
                .padding(start = 16.dp, end = if (shown?.action != null) 6.dp else 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(Z.GreenLight, RoundedCornerShape(50)))
            Text(
                shown?.message ?: "",
                style = mono(12, Z.White),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
            )
            val action = shown?.action
            val onAction = shown?.onAction
            if (action != null && onAction != null) {
                Text(
                    "[$action]",
                    style = mono(12, Z.GreenLight, FontWeight.Medium),
                    modifier =
                        Modifier.padding(start = 6.dp)
                            .clip(RoundedCornerShape(50))
                            .combinedClickableCompat {
                                visible = null
                                onAction()
                            }
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
    }
}
