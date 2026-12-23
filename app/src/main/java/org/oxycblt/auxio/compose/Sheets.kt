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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song

/** Bottom drawer: dimmed backdrop and a rounded sheet that slides up. */
@Composable
fun BottomDrawer(visible: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(250)), exit = fadeOut(tween(200))) {
        Box(
            Modifier.fillMaxSize()
                .background(Z.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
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
                    .background(Z.sheet, shape)
                    .border(1.dp, Z.sheetBorder, shape)
                    // swallow clicks so they don't hit the backdrop
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally)
                        .padding(bottom = 16.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .background(Z.borderStrong, RoundedCornerShape(2.dp)),
                )
                content()
            }
        }
    }
}

// Add-to-playlist drawer (1 tap add, inline create)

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
                stringResource(
                    if (target is DrawerTarget.NewOnly) R.string.ak_b_new_playlist
                    else R.string.ak_b_add_to_playlist,
                ),
                style = sans(14, Z.fg, FontWeight.Medium),
            )
            Text(
                when (target) {
                    is DrawerTarget.Songs -> target.subtitle
                    DrawerTarget.NewOnly -> stringResource(R.string.ak_b_create_empty_playlist)
                },
                style = mono(12, Z.secondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Text(
            stringResource(R.string.ak_b_close),
            style = mono(12, Z.muted),
            modifier = Modifier.clickable(onClick = onClose).padding(4.dp),
        )
    }

    Row(
        Modifier.padding(top = 12.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            Modifier.weight(1f)
                .background(Z.well, shape)
                .border(1.dp, Z.border, shape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            if (name.isEmpty()) {
                Text(
                    stringResource(R.string.ak_b_new_playlist_hint),
                    style = mono(12, Z.faint),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = mono(12, Z.fg),
                cursorBrush = SolidColor(Z.accentText),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions =
                    KeyboardActions(onDone = { if (name.isNotBlank()) onCreate(name.trim()) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.ak_b_create),
            style = mono(12, Z.onFg, FontWeight.Medium),
            modifier =
                Modifier.background(Z.fg, shape)
                    .clickable { if (name.isNotBlank()) onCreate(name.trim()) }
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
                        .background(Z.fill.copy(alpha = 0.7f), shape)
                        .border(1.dp, Z.border.copy(alpha = 0.8f), shape)
                        .clickable { onAssign(pl) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            pl.label(context),
                            style = sans(14, Z.fg),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            plural(R.plurals.ak_tracks, pl.songs.size),
                            style = mono(11, Z.muted),
                        )
                    }
                    Text(
                        stringResource(if (already) R.string.ak_b_saved else R.string.ak_b_add),
                        style = mono(12, if (already) Z.accentText else Z.secondary),
                    )
                }
            }
        }
    }
}

// Playlist actions (long press on a playlist)

sealed interface PlaylistAction {
    data object Play : PlaylistAction

    data object Shuffle : PlaylistAction

    data object PlayNext : PlaylistAction

    data object Queue : PlaylistAction

    data class Rename(val name: String) : PlaylistAction

    data class Export(val absolute: Boolean, val windows: Boolean) : PlaylistAction

    data object ImportInto : PlaylistAction

    data object ChangeCover : PlaylistAction

    data object RemoveCover : PlaylistAction

    data object Delete : PlaylistAction
}

@Composable
fun PlaylistMenuContent(
    playlist: Playlist,
    hasCustomCover: Boolean,
    onAction: (PlaylistAction) -> Unit,
) {
    val context = LocalContext.current
    var mode by remember(playlist) { mutableStateOf("menu") }
    var name by remember(playlist) { mutableStateOf(playlist.label(context)) }
    var absolute by remember { mutableStateOf(false) }
    var windows by remember { mutableStateOf(false) }

    Text(
        playlist.label(context),
        style = sans(18, Z.fg, FontWeight.Light),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        "${plural(R.plurals.ak_tracks, playlist.songs.size)} • ${formatTime(playlist.durationMs)}",
        style = mono(11, Z.muted),
        modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
    )

    when (mode) {
        "menu" ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MenuItem(stringResource(R.string.ak_b_play)) { onAction(PlaylistAction.Play) }
                MenuItem(stringResource(R.string.ak_b_shuffle)) { onAction(PlaylistAction.Shuffle) }
                MenuItem(stringResource(R.string.ak_b_play_next)) {
                    onAction(PlaylistAction.PlayNext)
                }
                MenuItem(stringResource(R.string.ak_b_add_to_queue)) {
                    onAction(PlaylistAction.Queue)
                }
                MenuItem(stringResource(R.string.ak_b_rename)) { mode = "rename" }
                MenuItem(stringResource(R.string.ak_b_change_cover)) {
                    onAction(PlaylistAction.ChangeCover)
                }
                if (hasCustomCover)
                    MenuItem(stringResource(R.string.ak_b_remove_cover)) {
                        onAction(PlaylistAction.RemoveCover)
                    }
                MenuItem(stringResource(R.string.ak_b_export_m3u)) { mode = "export" }
                MenuItem(stringResource(R.string.ak_b_replace_with_m3u)) {
                    onAction(PlaylistAction.ImportInto)
                }
                MenuItem(stringResource(R.string.ak_b_delete), color = Z.dangerText) {
                    mode = "delete"
                }
            }
        "rename" -> {
            val shape = RoundedCornerShape(12.dp)
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = mono(13, Z.fg),
                cursorBrush = SolidColor(Z.accentText),
                modifier =
                    Modifier.fillMaxWidth()
                        .background(Z.well, shape)
                        .border(1.dp, Z.accent, shape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
            )
            ConfirmRow(
                stringResource(R.string.ak_b_save),
                enabled = name.isNotBlank(),
                onCancel = { mode = "menu" },
            ) {
                onAction(PlaylistAction.Rename(name.trim()))
            }
        }
        "export" -> {
            ToggleLine(stringResource(R.string.ak_b_absolute_paths), absolute) { absolute = it }
            ToggleLine(stringResource(R.string.ak_b_windows_paths), windows) { windows = it }
            ConfirmRow(
                stringResource(R.string.ak_b_choose_destination),
                onCancel = { mode = "menu" },
            ) {
                onAction(PlaylistAction.Export(absolute, windows))
            }
        }
        "delete" -> {
            Text(
                stringResource(R.string.ak_b_delete_playlist_confirm, playlist.label(context)),
                style = sans(14, Z.body),
            )
            ConfirmRow(
                stringResource(R.string.ak_b_delete),
                danger = true,
                onCancel = { mode = "menu" },
            ) {
                onAction(PlaylistAction.Delete)
            }
        }
    }
}

@Composable
fun MenuItem(text: String, color: Color = Z.text, onClick: () -> Unit) {
    Text(
        text,
        style = sans(15, color),
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp, horizontal = 4.dp),
    )
}

@Composable
fun ToggleLine(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(checked)
        Text(text, style = sans(14, Z.soft), modifier = Modifier.padding(start = 12.dp))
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
        Text(
            stringResource(R.string.ak_b_cancel),
            style = mono(12, Z.secondary),
            modifier = Modifier.clickable(onClick = onCancel).padding(12.dp),
        )
        Text(
            label,
            style = mono(12, if (danger) Z.onDanger else Z.onAccent, FontWeight.Medium),
            modifier =
                Modifier.background(
                        when {
                            !enabled -> Z.borderStrong
                            danger -> Z.danger
                            else -> Z.accent
                        },
                        RoundedCornerShape(12.dp),
                    )
                    .clickable { if (enabled) onConfirm() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

// Remove-from-playlist confirmation

@Composable
fun RemoveFromPlaylistContent(
    song: Song,
    playlist: Playlist,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val context = LocalContext.current
    val occurrences = playlist.songs.count { it == song }
    Text(
        stringResource(R.string.ak_b_remove_from_playlist),
        style = sans(14, Z.fg, FontWeight.Medium),
    )
    Text(
        song.fullLabel(context),
        style = mono(12, Z.secondary),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
    )
    Text(
        if (occurrences > 1) {
            stringResource(
                R.string.ak_b_remove_from_confirm_many,
                playlist.label(context),
                formatCount(occurrences),
            )
        } else {
            stringResource(R.string.ak_b_remove_from_confirm, playlist.label(context))
        },
        style = sans(14, Z.body),
    )
    ConfirmRow(
        stringResource(R.string.ak_b_remove),
        danger = true,
        onCancel = onCancel,
        onConfirm = onConfirm,
    )
}

// Batch curation floating bar

@Composable
fun BatchBar(
    selected: List<Song>,
    onCancel: () -> Unit,
    onTags: () -> Unit,
    onSave: () -> Unit,
    onQueue: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val n = selected.size
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            .fillMaxWidth()
            .background(Z.fill, shape)
            .border(1.dp, Z.borderStrong, shape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    plural(R.plurals.ak_b_tracks_selected, n),
                    style = sans(12, Z.fg, FontWeight.Medium),
                )
                Text(stringResource(R.string.ak_b_quick_curation), style = mono(11, Z.secondary))
            }
            Text(
                stringResource(R.string.ak_b_cancel),
                style = mono(12, Z.secondary),
                modifier = Modifier.clickable(onClick = onCancel).padding(8.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.ak_b_queue),
                style = mono(12, if (n > 0) Z.soft else Z.faint),
                modifier = Modifier.clickable { if (n > 0) onQueue() }.padding(8.dp),
            )
            Text(
                stringResource(R.string.ak_b_tags),
                style = mono(12, if (n > 0) Z.soft else Z.faint),
                modifier =
                    Modifier.padding(end = 8.dp).clickable { if (n > 0) onTags() }.padding(8.dp),
            )
            Text(
                stringResource(R.string.ak_b_save_to_playlist),
                style = sans(12, Z.onAccent, FontWeight.Medium),
                modifier =
                    Modifier.background(
                            if (n > 0) Z.accent else Z.accent.copy(alpha = 0.4f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { if (n > 0) onSave() }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
            )
        }
    }
}

// Toast

@Composable
fun ToastHost(toast: Toast?, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf<Toast?>(null) }
    LaunchedEffect(toast) {
        if (toast != null) {
            visible = toast
            // Give the user time to reach an action like "desfazer".
            delay(if (toast.action != null) 4500 else 2200)
            if (visible == toast) visible = null
        }
    }
    // Keep the last toast around during the fade out.
    var last by remember { mutableStateOf<Toast?>(null) }
    if (visible != null) last = visible
    AnimatedVisibility(
        visible != null,
        modifier = modifier,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(200)),
    ) {
        val shown = last
        val shape = RoundedCornerShape(50)
        Row(
            Modifier.padding(horizontal = 16.dp)
                .background(Z.fill.copy(alpha = 0.95f), shape)
                .border(1.dp, Z.borderStrong, shape)
                .padding(
                    start = 16.dp,
                    end = if (shown?.action != null) 6.dp else 16.dp,
                    top = 8.dp,
                    bottom = 8.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(Z.accentText, RoundedCornerShape(50)))
            Text(
                shown?.message ?: "",
                style = mono(12, Z.fg),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
            )
            val action = shown?.action
            val onAction = shown?.onAction
            if (action != null && onAction != null) {
                Text(
                    "[$action]",
                    style = mono(12, Z.accentText, FontWeight.Medium),
                    modifier =
                        Modifier.padding(start = 6.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                visible = null
                                onAction()
                            }
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
    }
}
