/*
 * Copyright (c) 2026 wdlctrl
 * Dock.kt is part of akoue, a fork of Auxio.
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
import android.content.ContextWrapper
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.abs
import kotlinx.coroutines.delay
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.auxio.playback.state.RepeatMode

/** Idle time before the dock dims the screen. */
private const val DIM_AFTER_MS = 15_000L

/** Window brightness while dimmed (0..1). Close to the panel's minimum. */
private const val DIM_BRIGHTNESS = 0.01f

/** Don't yank the queue to the current track while the user is browsing it. */
private const val BROWSE_GRACE_MS = 8_000L

/**
 * "Modo estante": landscape now-playing for a phone sitting on a stand. Controls on the left,
 * queue on the right. Built to be left on for hours: the screen stays on only while music plays,
 * dims after [DIM_AFTER_MS] without touches, asks for 60 Hz and redraws at most once a second.
 */
@Composable
fun DockPlayer(ui: PlayerUi, actions: PlayerActions, onClose: () -> Unit) {
    val song = ui.song ?: return
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.activity() }

    var dimmed by remember { mutableStateOf(false) }
    var lastTouch by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }

    // Screen stays on only while playing; paused, the system timeout takes over again.
    DisposableEffect(view, ui.isPlaying) {
        view.keepScreenOn = ui.isPlaying
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(lastTouch) {
        delay(DIM_AFTER_MS)
        dimmed = true
    }

    DisposableEffect(activity, dimmed) {
        val window = activity?.window
        window?.setBrightness(if (dimmed) DIM_BRIGHTNESS else NO_OVERRIDE)
        onDispose { window?.setBrightness(NO_OVERRIDE) }
    }

    // Fullscreen + 60 Hz for as long as the dock is up.
    DisposableEffect(activity) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, view)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        val previousMode = window.attributes.preferredDisplayModeId
        activity.sixtyHzMode()?.let { id ->
            window.attributes = window.attributes.apply { preferredDisplayModeId = id }
        }
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            window.attributes = window.attributes.apply { preferredDisplayModeId = previousMode }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Z.Bg).pointerInput(Unit) {
            // Watch every touch (without consuming it) to restart the dim timer.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                lastTouch = SystemClock.uptimeMillis()
            }
        },
    ) {
        Row(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .alpha(if (dimmed) 0.55f else 1f),
        ) {
            DockControls(ui, actions, onClose, Modifier.weight(0.46f).fillMaxHeight())
            Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 24.dp).background(Z.Zinc900))
            DockQueue(ui, actions, lastTouch, Modifier.weight(0.54f).fillMaxHeight())
        }

        // While dimmed, the first touch only wakes the screen: it never reaches a button.
        if (dimmed) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        dimmed = false
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
            )
        }
    }
}

@Composable
private fun DockControls(
    ui: PlayerUi,
    actions: PlayerActions,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val song = ui.song ?: return
    val context = LocalContext.current

    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = song.durationMs.coerceAtLeast(1)
    // Whole seconds only: the bar and the clock change once a second, not ten times.
    val seconds = ui.positionMs / 1000
    val shown = if (dragging) dragValue else seconds * 1000f / duration

    Column(
        modifier.padding(start = 24.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClose).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.ChevronDown, null, tint = Z.Zinc500, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.ak_c_back),
                    style = mono(11, Z.Zinc500),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            Box(Modifier.weight(1f))
            Text(song.techBadge(), style = mono(10, Z.Zinc600))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(
                cover = song.cover,
                code = codeFor(song.artistLabel(context), song.track),
                caption = null,
                size = 104.dp,
                corner = 12.dp,
            )
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text(
                    song.label(context),
                    style = sans(22, Z.White, FontWeight.Light),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artistLabel(context),
                    style = sans(15, Z.Zinc400, FontWeight.Light),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    song.album.label(context),
                    style = mono(11, Z.Zinc600),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        Column {
            Scrubber(
                fraction = shown.coerceIn(0f, 1f),
                dragging = dragging,
                onDrag = {
                    dragging = true
                    dragValue = it
                },
                onRelease = {
                    actions.seek((dragValue * duration).toLong())
                    dragging = false
                },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(
                    formatTime(if (dragging) (dragValue * duration).toLong() else seconds * 1000),
                    style = mono(11),
                )
                Box(Modifier.weight(1f))
                Text(formatTime(song.durationMs), style = mono(11))
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(
                Icons.Shuffle,
                onClick = actions.shuffle,
                size = 48,
                iconSize = 20,
                tint = if (ui.shuffled) Z.AccentLight else Z.Zinc600,
            )
            IconBtn(Icons.Prev, onClick = actions.prev, size = 68, iconSize = 30, tint = Z.Zinc300)
            IconBtn(
                if (ui.isPlaying) Icons.Pause else Icons.Play,
                onClick = actions.toggle,
                size = 76,
                iconSize = 30,
                tint = Z.Bg,
                background = Z.White,
            )
            IconBtn(Icons.Next, onClick = actions.next, size = 68, iconSize = 30, tint = Z.Zinc300)
            IconBtn(
                if (ui.repeatMode == RepeatMode.TRACK) Icons.RepeatOne else Icons.Repeat,
                onClick = actions.repeat,
                size = 48,
                iconSize = 20,
                tint = if (ui.repeatMode == RepeatMode.NONE) Z.Zinc600 else Z.AccentLight,
            )
        }
    }
}

@Composable
private fun DockQueue(ui: PlayerUi, actions: PlayerActions, lastTouch: Long, modifier: Modifier) {
    val context = LocalContext.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (ui.index - 1).coerceAtLeast(0))

    // Follow the playing track, unless the user is in the middle of browsing the list.
    LaunchedEffect(ui.index) {
        if (SystemClock.uptimeMillis() - lastTouch > BROWSE_GRACE_MS) {
            listState.animateScrollToItem((ui.index - 1).coerceAtLeast(0))
        }
    }

    Column(modifier.padding(top = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 24.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConsoleLabel(stringResource(R.string.ak_c_queue), Modifier.weight(1f))
            ConsoleLabel("${ui.index + 1}/${ui.queue.size}")
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 8.dp, end = 16.dp, bottom = 24.dp),
        ) {
            itemsIndexed(ui.queue, key = { i, s -> "$i-${s.uid}" }) { i, song ->
                val current = i == ui.index
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (current) Z.Zinc900 else Color.Transparent)
                        .clickable { actions.gotoQueue(i) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Static marker instead of the animated EqBars: no endless redraws here.
                    if (current) {
                        Box(Modifier.width(34.dp)) {
                            Icon(
                                if (ui.isPlaying) Icons.Play else Icons.Pause,
                                null,
                                tint = Z.AccentLight,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    } else {
                        Text(
                            "%02d".format(i + 1),
                            style = mono(11, Z.Zinc600),
                            modifier = Modifier.width(34.dp),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            song.label(context),
                            style =
                                if (current) sans(16, Z.AccentLight, FontWeight.Medium)
                                else sans(16, if (i < ui.index) Z.Zinc500 else Z.Zinc100),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            song.artistLabel(context),
                            style = sans(12, Z.Zinc500),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(formatTime(song.durationMs), style = mono(11, Z.Zinc600))
                }
            }
        }
    }
}

private const val NO_OVERRIDE = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

private fun android.view.Window.setBrightness(value: Float) {
    attributes = attributes.apply { screenBrightness = value }
}

private tailrec fun Context.activity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

/** Display mode at the current resolution whose refresh rate is closest to 60 Hz. */
@Suppress("DEPRECATION")
private fun Activity.sixtyHzMode(): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
    val display = windowManager.defaultDisplay
    val current = display.mode
    return display.supportedModes
        .filter {
            it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
        }
        .minByOrNull { abs(it.refreshRate - 60f) }
        ?.modeId
}
