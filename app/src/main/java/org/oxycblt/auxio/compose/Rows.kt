/*
 * Copyright (c) 2026 wdlctrl
 * Rows.kt is part of akoue, a fork of Auxio.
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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.Artist
import org.oxycblt.musikr.Genre
import org.oxycblt.musikr.Playlist
import org.oxycblt.musikr.Song

// Song row: tap to play, swipe right (or "+") to add to a playlist, checkbox in batch mode.

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    batchMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAdd: () -> Unit,
    leading: String? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val maxPx = with(density) { 140.dp.toPx() }
    val triggerPx = with(density) { 75.dp.toPx() }
    val currentOnAdd by rememberUpdatedState(onAdd)
    val currentBatch by rememberUpdatedState(batchMode)

    Box(Modifier.fillMaxWidth()) {
        // Accent "add to playlist" layer revealed by the swipe.
        Box(
            Modifier.matchParentSize()
                .alpha((offset.value / (triggerPx)).coerceIn(0f, 1f))
                .background(Brush.horizontalGradient(listOf(Z.Accent, Z.AccentDark))),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                stringResource(R.string.ak_c_swipe_add_to_playlist),
                style = sans(12, Z.Bg, FontWeight.SemiBold).copy(letterSpacing = 0.6.sp),
                modifier = Modifier.padding(start = 20.dp),
            )
        }

        Row(
            Modifier.fillMaxWidth()
                .graphicsLayer { translationX = offset.value }
                .background(Z.Bg)
                .pointerInput(Unit) {
                    // Only claim right-ward drags so the panorama pager still receives left swipes
                    // and the list still scrolls vertically.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (currentBatch) return@awaitEachGesture
                        var total = 0f
                        val start =
                            awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                if (over > 0f) {
                                    change.consume()
                                    total = over
                                }
                            } ?: return@awaitEachGesture
                        scope.launch { offset.snapTo(total.coerceIn(0f, maxPx)) }
                        horizontalDrag(start.id) { change ->
                            total += change.positionChange().x
                            change.consume()
                            scope.launch { offset.snapTo(total.coerceIn(0f, maxPx)) }
                        }
                        if (offset.value > triggerPx) currentOnAdd()
                        scope.launch { offset.animateTo(0f, tween(250)) }
                    }
                }
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = Z.Zinc500),
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (batchMode) {
                CheckBox(isSelected)
                Spacer(Modifier.width(12.dp))
            } else if (leading != null) {
                Text(
                    leading,
                    style = mono(11, Z.Zinc600),
                    modifier = Modifier.width(28.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    song.label(context),
                    style =
                        if (isCurrent) sans(15, Z.AccentLight, FontWeight.Medium)
                        else sans(15, Z.Zinc100),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        song.artistLabel(context),
                        style = sans(12, Z.Zinc500),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text("  •  ", style = sans(12, Z.Zinc600))
                    Text(song.format.shortName(), style = mono(10, Z.Zinc600))
                }
            }
            val plays = LocalPlays.current[song]?.count ?: 0
            if (plays > 0) {
                Text(
                    "▶$plays",
                    style = mono(10, Z.Zinc600),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(
                formatTime(song.durationMs),
                style = mono(11, Z.Zinc600),
                modifier = Modifier.padding(start = 8.dp),
            )
            if (!batchMode) {
                IconBtn(
                    Icons.Plus,
                    onClick = onAdd,
                    size = 32,
                    iconSize = 16,
                    tint = Z.Zinc500,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

@Composable
fun CheckBox(checked: Boolean) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(20.dp)
            .clip(shape)
            .background(if (checked) Z.Accent else Color.Transparent)
            .border(1.dp, if (checked) Z.Accent else Z.Zinc700, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Check, null, tint = Z.Bg, modifier = Modifier.size(14.dp))
    }
}

// Album / artist rows

@Composable
fun AlbumRow(album: Album, onClick: () -> Unit, onPlay: () -> Unit) {
    val context = LocalContext.current
    val name = album.label(context)
    PressableRow(onClick) {
        Artwork(
            album.covers.prominent(),
            codeFor(name, album.dates?.min?.year?.rem(100)),
            null,
            size = 52.dp,
            corner = 10.dp,
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(name, style = sans(15), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(album.artistLabel(context), album.yearLabel(context))
                    .joinToString("  •  "),
                style = sans(12, Z.Zinc500),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                album.songs.visible(LocalHidden.current).let { songs ->
                    "${plural(R.plurals.ak_tracks, songs.size)} • ${formatTime(songs.sumOf { it.durationMs })}"
                },
                style = mono(10, Z.Zinc600),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        PlayCircle(onPlay)
    }
}

@Composable
fun ArtistRow(artist: Artist, onClick: () -> Unit, onPlay: () -> Unit) {
    val context = LocalContext.current
    val name = artist.label(context)
    PressableRow(onClick) {
        Artwork(
            artist.covers.prominent(),
            codeFor(name, null),
            null,
            size = 48.dp,
            circle = true,
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(name, style = sans(15), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                artist.summary(context, LocalHidden.current),
                style = mono(11, Z.Zinc500),
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        PlayCircle(onPlay)
    }
}

@Composable
fun GenreRow(genre: Genre, onClick: () -> Unit, onPlay: () -> Unit) {
    val context = LocalContext.current
    val name = genre.label(context)
    val hidden = LocalHidden.current
    val songs = genre.songs.visible(hidden)
    PressableRow(onClick) {
        Artwork(genre.covers.prominent(), codeFor(name, null), null, size = 48.dp, corner = 10.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(name, style = sans(15), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${plural(R.plurals.ak_artists, genre.artists.count { a -> a.songs.any { it !in hidden } })} • " +
                    plural(R.plurals.ak_tracks, songs.size),
                style = mono(11, Z.Zinc500),
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        PlayCircle(onPlay)
    }
}

@Composable
private fun PressableRow(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

// Playlist cards and folder rows

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistCard(
    playlist: Playlist,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onMenu: () -> Unit,
) {
    val context = LocalContext.current
    val name = playlist.label(context)
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(Z.Surface1)
            .border(1.dp, Z.Zinc900, shape)
            .combinedClickable(onClick = onOpen, onLongClick = onMenu)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(playlist.artwork(), codeFor(name, null), null, size = 52.dp, corner = 10.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                name,
                style = sans(16),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                playlist.songs.visible(LocalHidden.current).let { songs ->
                    "${plural(R.plurals.ak_tracks, songs.size)}  •  ${formatTime(songs.sumOf { it.durationMs })}"
                },
                style = mono(11, Z.Zinc500),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        IconBtn(Icons.More, onClick = onMenu, size = 36, iconSize = 18, tint = Z.Zinc600)
        Spacer(Modifier.width(4.dp))
        IconBtn(
            Icons.Play,
            onClick = onPlay,
            size = 40,
            iconSize = 16,
            tint = Z.White,
            background = Z.Zinc900,
        )
    }
}

@Composable
fun FolderRow(folder: Folder, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(Z.Bar)
            .border(1.dp, Z.Zinc900.copy(alpha = 0.9f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Folder, null, tint = Z.Zinc500, modifier = Modifier.size(16.dp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(
                folder.name,
                style = mono(12, Z.Zinc200),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                folder.fullPath,
                style = mono(10, Z.Zinc600),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Text("${folder.songs.size}", style = mono(12, Z.Zinc500))
    }
}

// Small shared pieces

@Composable
fun PlayCircle(onClick: () -> Unit) =
    IconBtn(
        Icons.Play,
        onClick = onClick,
        size = 36,
        iconSize = 14,
        tint = Z.Zinc300,
        background = Z.Zinc900,
    )

/**
 * The "playing" equalizer bars. Animated only while [active]: the animation redraws the screen
 * every frame, so when paused the bars are drawn still instead of animating out of sight.
 */
@Composable
fun EqBars(active: Boolean) {
    Row(
        Modifier.height(12.dp).alpha(if (active) 1f else 0.25f),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (active) {
            val transition = rememberInfiniteTransition(label = "eq")
            listOf(0, 200, 400).forEach { delay ->
                val h by
                    transition.animateFloat(
                        initialValue = 3f,
                        targetValue = 12f,
                        animationSpec =
                            infiniteRepeatable(
                                tween(400, delayMillis = delay),
                                repeatMode = RepeatMode.Reverse,
                            ),
                        label = "bar",
                    )
                EqBar { h }
            }
        } else {
            repeat(3) { EqBar { 3f } }
        }
    }
}

/** One bar; [height] is read in the layout phase, so animating it doesn't recompose. */
@Composable
private fun EqBar(height: () -> Float) {
    Box(
        Modifier.width(2.dp)
            .layout { measurable, constraints ->
                val px = height().dp.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(2.dp.roundToPx(), px))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .background(Z.Accent),
    )
}

/** "[texto]" console-style button. */
/** Selectable option pill: white when selected. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Text(
        text,
        style = mono(12, if (selected) Z.Bg else Z.Zinc300, FontWeight.Medium),
        modifier =
            Modifier.clip(shape)
                .background(if (selected) Z.White else Z.Zinc900, shape)
                .border(1.dp, if (selected) Z.White else Z.Zinc800, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

@Composable
fun ConsoleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(6.dp)
    Text(
        text,
        style = mono(11, if (!enabled) Z.Zinc600 else if (active) Z.AccentLight else Z.Zinc400),
        modifier =
            modifier
                .clip(shape)
                .background(Z.Zinc900.copy(alpha = 0.9f))
                .border(1.dp, if (active) Z.Accent.copy(alpha = 0.4f) else Z.Zinc800, shape)
                .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun IconBtn(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 40,
    iconSize: Int = 20,
    tint: Color = Z.Zinc400,
    background: Color = Color.Transparent,
    shape: Shape = CircleShape,
) {
    Box(
        modifier.size(size.dp).clip(shape).background(background).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize.dp))
    }
}

/** Small monospace label, like "ÍNDICE" or "INDEX: 1.500 FAIXAS". */
@Composable
fun ConsoleLabel(text: String, modifier: Modifier = Modifier, color: Color = Z.Zinc500) {
    Text(
        text,
        style = mono(11, color),
        modifier = modifier,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
