/*
 * Copyright (c) 2026 wdlctrl
 * Player.kt is part of akoue, a fork of Auxio.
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

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.auxio.playback.PlaybackViewModel
import org.oxycblt.auxio.playback.state.RepeatMode
import org.oxycblt.musikr.Song

/** Plain playback state collected from [PlaybackViewModel]. */
data class PlayerUi(
    val song: Song?,
    val isPlaying: Boolean,
    /**
     * Reads the current position. A function, not a value: it changes ten times a second, and only
     * the composables (or draw calls) that call it should be redone, not every screen holding this.
     */
    val positionMs: () -> Long,
    val repeatMode: RepeatMode,
    val shuffled: Boolean,
    val queue: List<Song>,
    val index: Int,
)

class PlayerActions(
    val toggle: () -> Unit,
    val next: () -> Unit,
    val prev: () -> Unit,
    val seek: (Long) -> Unit,
    val shuffle: () -> Unit,
    val repeat: () -> Unit,
    val gotoQueue: (Int) -> Unit,
    val removeFromQueue: (Int) -> Unit,
)

// Mini player

@Composable
fun MiniPlayer(ui: PlayerUi, actions: PlayerActions, onOpen: () -> Unit, onAdd: () -> Unit) {
    val song = ui.song ?: return
    val context = LocalContext.current
    val open by rememberUpdatedState(onOpen)

    Column(
        Modifier.fillMaxWidth()
            .background(Z.bar.copy(alpha = 0.95f))
            .clickable(onClick = onOpen)
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, drag -> if (drag < -12) open() }
            },
    ) {
        // Micro progress bar on the top edge
        // Drawn from the position at draw time: the ticks redraw this line, nothing is recomposed.
        val progressColor = Z.fg
        Box(
            Modifier.fillMaxWidth().height(2.dp).background(Z.fill).drawBehind {
                val fraction =
                    if (song.durationMs > 0) ui.positionMs().toFloat() / song.durationMs else 0f
                drawRect(
                    progressColor,
                    size = Size(size.width * fraction.coerceIn(0f, 1f), size.height),
                )
            },
        )
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 20.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
                .navigationBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EqBars(ui.isPlaying)
                    Text(
                        song.label(context),
                        style = sans(14, Z.fg, FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Text(
                    "${song.artistLabel(context)} • ${song.techShort()}",
                    style = mono(12, Z.secondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            IconBtn(Icons.Plus, onClick = onAdd, size = 40, iconSize = 20, tint = Z.secondary)
            Spacer(Modifier.width(4.dp))
            IconBtn(
                if (ui.isPlaying) Icons.Pause else Icons.Play,
                onClick = actions.toggle,
                size = 40,
                iconSize = 16,
                tint = Z.onFg,
                background = Z.fg,
            )
        }
    }
}

// Fullscreen "tocando agora"

@Composable
fun NowPlayingScreen(
    ui: PlayerUi,
    actions: PlayerActions,
    onClose: () -> Unit,
    onAdd: () -> Unit,
    onQueue: () -> Unit,
    onRadio: () -> Unit,
    /** Double tap on the cover; true when the song was added (the cover pulses). */
    onQuickAdd: () -> Boolean,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
) {
    val song = ui.song ?: return
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        DockPlayer(ui, actions, onClose)
        return
    }
    val context = LocalContext.current
    val albumName = song.album.label(context)
    val close by rememberUpdatedState(onClose)

    Column(
        Modifier.fillMaxSize()
            .background(Z.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, drag -> if (drag > 18) close() }
            },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClose).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.ChevronDown, null, tint = Z.secondary, modifier = Modifier.size(20.dp))
                Text(
                    stringResource(R.string.ak_c_back),
                    style = mono(12, Z.secondary),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                song.techBadge(),
                style = mono(11, Z.accentText),
                modifier =
                    Modifier.background(Z.fill, RoundedCornerShape(4.dp))
                        .border(1.dp, Z.border, RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val side = min(maxWidth * 0.82f, maxHeight * 0.9f)
            val swipe = remember { Animatable(0f) }
            val scope = rememberCoroutineScope()
            val next by rememberUpdatedState(actions.next)
            val prev by rememberUpdatedState(actions.prev)
            val openAlbum by rememberUpdatedState(onOpenAlbum)
            val quickAdd by rememberUpdatedState(onQuickAdd)
            val pulse = remember { Animatable(1f) }
            val haptics = LocalHapticFeedback.current
            Artwork(
                cover = song.cover,
                code = codeFor(song.artistLabel(context), song.track),
                caption =
                    listOfNotNull(albumName, song.album.yearLabel(context)).joinToString(" // "),
                size = side,
                corner = 18.dp,
                modifier =
                    Modifier.graphicsLayer {
                            translationX = swipe.value
                            scaleX = pulse.value
                            scaleY = pulse.value
                            alpha = 1f - (abs(swipe.value) / size.width).coerceIn(0f, 0.6f)
                        }
                        .shadow(24.dp, artShape(18.dp))
                        // Swipe the cover sideways: left = next track, right = previous.
                        .pointerInput(Unit) {
                            val threshold = size.width * 0.25f
                            var dx = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dx = swipe.value },
                                onDragEnd = {
                                    scope.launch {
                                        if (abs(dx) > threshold) {
                                            val out = if (dx < 0) -size.width else size.width
                                            swipe.animateTo(out.toFloat(), tween(140))
                                            if (dx < 0) next() else prev()
                                            swipe.snapTo(-out * 0.4f)
                                        }
                                        swipe.animateTo(0f, spring())
                                    }
                                },
                                onDragCancel = { scope.launch { swipe.animateTo(0f, spring()) } },
                            ) { change, drag ->
                                change.consume()
                                dx += drag
                                scope.launch { swipe.snapTo(dx) }
                            }
                        }
                        // Tap opens the album; double tap adds to the last used playlist.
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { openAlbum() },
                                onDoubleTap = {
                                    if (quickAdd()) {
                                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                        scope.launch {
                                            pulse.animateTo(1.06f, tween(90))
                                            pulse.animateTo(1f, spring())
                                        }
                                    }
                                },
                            )
                        },
            )
        }

        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    song.label(context),
                    style = sans(24, Z.fg, FontWeight.Light),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artistLabel(context),
                    style = sans(16, Z.secondary, FontWeight.Light),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp).clickable(onClick = onOpenArtist),
                )
                val plays = LocalPlays.current[song]?.count ?: 0
                if (plays > 0) {
                    Text(
                        stringResource(
                            R.string.ak_c_played_times,
                            plural(R.plurals.ak_times, plays),
                        ),
                        style = mono(11, Z.faint),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Row(
                Modifier.padding(start = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Z.fill)
                    .border(1.dp, Z.border, RoundedCornerShape(12.dp))
                    .clickable(onClick = onAdd)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("+", style = mono(14, Z.accentText))
                Text(
                    stringResource(R.string.ak_c_playlist),
                    style = mono(12, Z.fg),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        SeekBar(ui.positionMs, song.durationMs, actions.seek, timeTopPadding = 2.dp)

        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(
                Icons.Shuffle,
                onClick = actions.shuffle,
                size = 44,
                iconSize = 20,
                tint = if (ui.shuffled) Z.accentText else Z.faint,
            )
            IconBtn(Icons.Prev, onClick = actions.prev, size = 60, iconSize = 28, tint = Z.body)
            IconBtn(
                if (ui.isPlaying) Icons.Pause else Icons.Play,
                onClick = actions.toggle,
                size = 68,
                iconSize = 28,
                tint = Z.onFg,
                background = Z.fg,
            )
            IconBtn(Icons.Next, onClick = actions.next, size = 60, iconSize = 28, tint = Z.body)
            IconBtn(
                if (ui.repeatMode == RepeatMode.TRACK) Icons.RepeatOne else Icons.Repeat,
                onClick = actions.repeat,
                size = 44,
                iconSize = 20,
                tint = if (ui.repeatMode == RepeatMode.NONE) Z.faint else Z.accentText,
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            val remaining = (ui.queue.size - ui.index - 1).coerceAtLeast(0)
            ConsoleButton(
                stringResource(R.string.ak_c_queue_button, ui.index + 1, ui.queue.size, remaining),
                onClick = onQueue,
            )
            ConsoleButton(stringResource(R.string.ak_c_radio_button), onClick = onRadio)
        }
    }
}

// Queue

@Composable
fun QueueScreen(ui: PlayerUi, actions: PlayerActions, onClose: () -> Unit) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { listState.scrollToItem((ui.index - 2).coerceAtLeast(0)) }

    Column(Modifier.fillMaxSize().background(Z.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(Icons.ChevronDown, onClick = onClose, size = 36, iconSize = 20)
            Text(
                stringResource(R.string.ak_c_queue),
                style = sans(40, Z.fg, FontWeight.ExtraLight),
                modifier = Modifier.padding(start = 8.dp).weight(1f),
            )
            ConsoleLabel("${ui.index + 1}/${ui.queue.size}")
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 40.dp, start = 8.dp, end = 8.dp),
        ) {
            itemsIndexed(ui.queue, key = { i, s -> "$i-${s.uid}" }) { i, song ->
                val current = i == ui.index
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (current) Z.fill else Color.Transparent)
                        .clickable { actions.gotoQueue(i) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "%02d".format(i + 1),
                        style = mono(11, if (current) Z.accentText else Z.faint),
                        modifier = Modifier.width(34.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            song.label(context),
                            style =
                                if (current) sans(15, Z.accentText, FontWeight.Medium)
                                else sans(15, if (i < ui.index) Z.muted else Z.text),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            song.artistLabel(context),
                            style = sans(12, Z.muted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!current) {
                        IconBtn(
                            Icons.Close,
                            onClick = { actions.removeFromQueue(i) },
                            size = 32,
                            iconSize = 14,
                            tint = Z.faint,
                        )
                    } else {
                        EqBars(ui.isPlaying)
                    }
                }
            }
        }
    }
}

/**
 * [Scrubber] with the elapsed and total time below it. It reads [positionMs] itself, so the
 * position ticks recompose only this and not the screen around it. With [wholeSeconds] it
 * recomposes once a second at most (the dock, left on for hours); otherwise on every tick, for a
 * smooth bar.
 */
@Composable
internal fun SeekBar(
    positionMs: () -> Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    wholeSeconds: Boolean = false,
    timeTopPadding: Dp = 0.dp,
) {
    // Scrubber keeps its own value while the finger is down.
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = durationMs.coerceAtLeast(1)
    val position by
        remember(positionMs, wholeSeconds) {
            derivedStateOf { if (wholeSeconds) positionMs() / 1000 * 1000 else positionMs() }
        }
    val shown = if (dragging) dragValue else position.toFloat() / duration

    Scrubber(
        fraction = shown.coerceIn(0f, 1f),
        dragging = dragging,
        onDrag = {
            dragging = true
            dragValue = it
        },
        onRelease = {
            onSeek((dragValue * duration).toLong())
            dragging = false
        },
    )
    Row(Modifier.fillMaxWidth().padding(top = timeTopPadding)) {
        Text(
            formatTime(if (dragging) (dragValue * duration).toLong() else position),
            style = mono(11),
        )
        Spacer(Modifier.weight(1f))
        Text(formatTime(durationMs), style = mono(11))
    }
}

/** Tactile scrubber: 3dp track, white glowing thumb that grows while dragging. */
@Composable
internal fun Scrubber(
    fraction: Float,
    dragging: Boolean,
    onDrag: (Float) -> Unit,
    onRelease: () -> Unit,
) {
    val scale by animateFloatAsState(if (dragging) 1.45f else 1f, label = "thumb")
    // The gesture loop outlives recompositions; read the latest callbacks (and with them the
    // current song's duration) instead of the ones captured on first composition.
    val drag by rememberUpdatedState(onDrag)
    val release by rememberUpdatedState(onRelease)
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(28.dp).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                drag((down.position.x / size.width).coerceIn(0f, 1f))
                do {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    drag((change.position.x / size.width).coerceIn(0f, 1f))
                    change.consume()
                } while (change.pressed)
                release()
            }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumb = 14.dp * scale
        Box(Modifier.fillMaxWidth().height(3.dp).background(Z.border, RoundedCornerShape(2.dp))) {
            Box(
                Modifier.fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(Z.fg, RoundedCornerShape(2.dp)),
            )
        }
        Box(
            Modifier.offset(x = (maxWidth - thumb) * fraction)
                .size(thumb)
                .shadow(6.dp, CircleShape)
                .background(Z.fg, CircleShape),
        )
    }
}
