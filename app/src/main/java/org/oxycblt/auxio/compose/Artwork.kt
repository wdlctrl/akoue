/*
 * Copyright (c) 2026 wdlctrl
 * Artwork.kt is part of akoue, a fork of Auxio.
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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import org.oxycblt.auxio.compose.theme.Inter
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.covers.Cover
import org.oxycblt.musikr.covers.CoverCollection

/** The app-wide Coil [ImageLoader] (provided by Hilt, knows how to fetch musikr covers). */
val LocalImageLoader = staticCompositionLocalOf<ImageLoader> { error("No ImageLoader provided") }

fun CoverCollection.prominent(): Cover? =
    covers.groupBy { it.id }.maxByOrNull { it.value.size }?.value?.firstOrNull()

fun Album.prominentCover(): Cover? = covers.prominent()

/**
 * Real cover art when available, otherwise the generative typographic art from the prototype.
 * [showFallbackText] controls whether small thumbnails show just initials.
 */
@Composable
fun Artwork(
    cover: Cover?,
    code: String,
    caption: String?,
    modifier: Modifier = Modifier,
    size: Dp,
    corner: Dp = 16.dp,
    circle: Boolean = false,
) {
    val round = circle || UiPrefs.coverShape == CoverShape.ROUND
    val shape = artShape(corner, circle)
    var failed by remember(cover?.id) { mutableStateOf(false) }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(Z.Surface1)
            .border(1.dp, Z.Zinc800.copy(alpha = 0.8f), shape),
    ) {
        if (cover == null || failed) {
            GeneratedArt(code, caption, size, round)
        } else {
            AsyncImage(
                model = cover,
                imageLoader = LocalImageLoader.current,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The shape covers use, following the user's "formato da capa" preference. */
fun artShape(corner: Dp, circle: Boolean = false): Shape =
    if (circle || UiPrefs.coverShape == CoverShape.ROUND) CircleShape else RoundedCornerShape(corner)

@Composable
private fun GeneratedArt(code: String, caption: String?, size: Dp, round: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val big = size >= 120.dp
        // Subtle geometric rings in the top right corner.
        Box(
            Modifier.size(size * 0.7f)
                .offset(x = size * 0.45f, y = -size * 0.16f)
                .border(1.dp, Z.Zinc800.copy(alpha = 0.6f), CircleShape),
        )
        Box(
            Modifier.size(size * 0.5f)
                .offset(x = size * 0.58f, y = -size * 0.06f)
                .border(1.dp, Z.Zinc700.copy(alpha = 0.4f), CircleShape),
        )
        if (big && round) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(32.dp).height(2.dp).background(Z.White))
                Text(
                    code,
                    fontFamily = Inter,
                    fontWeight = FontWeight.ExtraLight,
                    fontSize = (size.value * 0.14f).sp,
                    letterSpacing = (-1).sp,
                    color = Z.Zinc200,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        } else if (big) {
            if (caption != null) {
                Text(
                    caption.uppercase(),
                    style = mono(10, Z.Zinc500).copy(letterSpacing = 2.sp),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.TopStart).padding(size * 0.09f),
                )
            }
            Column(Modifier.align(Alignment.BottomStart).padding(size * 0.09f)) {
                Box(Modifier.width(32.dp).height(2.dp).background(Z.White))
                Text(
                    code,
                    fontFamily = Inter,
                    fontWeight = FontWeight.ExtraLight,
                    fontSize = (size.value * 0.14f).sp,
                    letterSpacing = (-1).sp,
                    color = Z.Zinc200,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        } else {
            Text(
                code.substringBefore('—'),
                style = mono((size.value * 0.28f).toInt().coerceAtLeast(9), Z.Zinc400),
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}
