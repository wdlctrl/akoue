/*
 * Copyright (c) 2026 wdlctrl
 * Theme.kt is part of akoue, a fork of Auxio.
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

package org.oxycblt.auxio.compose.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.UiPrefs

/** Palette taken from the Z-TERM prototype: pure black, zinc greys and an emerald accent. */
object Z {
    val Bg = Color(0xFF000000)
    val Surface1 = Color(0xFF0C0C0E)
    val Surface2 = Color(0xFF161616)
    val Sheet = Color(0xFF0E0E10)
    val Field = Color(0xFF0D0D0F)
    val Pressed = Color(0xFF111111)

    val Zinc950 = Color(0xFF09090B)
    val Zinc900 = Color(0xFF18181B)
    val Zinc800 = Color(0xFF27272A)
    val Zinc700 = Color(0xFF3F3F46)
    val Zinc600 = Color(0xFF52525B)
    val Zinc500 = Color(0xFF71717A)
    val Zinc400 = Color(0xFFA1A1AA)
    val Zinc300 = Color(0xFFD4D4D8)
    val Zinc200 = Color(0xFFE4E4E7)
    val Zinc100 = Color(0xFFF4F4F5)

    val White = Color(0xFFFFFFFF)
    // Accent, chosen by the user (see UiPrefs). Getters read Compose state, so changes recompose.
    val Green: Color
        get() = UiPrefs.accent.main
    val GreenDark: Color
        get() = UiPrefs.accent.dark
    val GreenLight: Color
        get() = UiPrefs.accent.light
    val Amber = Color(0xFFF59E0B)
}

val Inter =
    FontFamily(
        Font(R.font.inter_200, FontWeight.ExtraLight),
        Font(R.font.inter_300, FontWeight.Light),
        Font(R.font.inter_400, FontWeight.Normal),
        Font(R.font.inter_500, FontWeight.Medium),
        Font(R.font.inter_600, FontWeight.SemiBold),
    )

val Mono =
    FontFamily(
        Font(R.font.jbmono_400, FontWeight.Normal),
        Font(R.font.jbmono_500, FontWeight.Medium),
    )

/** Small monospace "console" label, the workhorse of the design. */
fun mono(size: Int = 11, color: Color = Z.Zinc500, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Mono, fontSize = size.sp, color = color, fontWeight = weight)

fun sans(size: Int = 15, color: Color = Z.Zinc100, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, color = color, fontWeight = weight)

@Composable
fun ZTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme =
            darkColorScheme(
                primary = Z.White,
                onPrimary = Z.Bg,
                secondary = Z.Green,
                background = Z.Bg,
                surface = Z.Bg,
                onBackground = Z.White,
                onSurface = Z.White,
            ),
        content = content,
    )
}
