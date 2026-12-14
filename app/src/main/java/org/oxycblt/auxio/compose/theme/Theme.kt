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
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.UiPrefs

/**
 * One palette, by role. Text goes from [fg] (strongest) through [text], [soft], [body],
 * [secondary], [muted] down to [faint]; surfaces from [bg] up to [fill]. The dark palette is pure
 * black for OLED; the light one mirrors it on near-white.
 */
@Immutable
class ZColors(
    val isLight: Boolean,
    val bg: Color,
    /** Cards and the cover placeholder. */
    val surface: Color,
    /** Bottom drawers. */
    val sheet: Color,
    val sheetBorder: Color,
    /** Text fields on the main screens. */
    val field: Color,
    /** Mini player and folder rows. */
    val bar: Color,
    /** Dims the screen behind bottom drawers. */
    val scrim: Color,
    /** Text fields inside drawers. */
    val well: Color,
    /** Chips, secondary buttons, the current queue row, dividers. */
    val fill: Color,
    val border: Color,
    /** Stronger border; also the disabled button background. */
    val borderStrong: Color,
    val faint: Color,
    val muted: Color,
    val secondary: Color,
    val body: Color,
    val soft: Color,
    val text: Color,
    /** Strongest foreground; also the background of the main (inverted) buttons. */
    val fg: Color,
    /** Text and icons on [fg]. */
    val onFg: Color,
    /** Warnings: indexing, pending permission. */
    val warn: Color,
    /** Destructive actions: text. */
    val dangerText: Color,
)

val DarkColors =
    ZColors(
        isLight = false,
        bg = Color(0xFF000000),
        surface = Color(0xFF0C0C0E),
        sheet = Color(0xFF0E0E10),
        sheetBorder = Color(0xFF26262A),
        field = Color(0xFF0D0D0F),
        bar = Color(0xFF0B0B0D),
        scrim = Color(0xC7000000),
        well = Color(0xFF09090B),
        fill = Color(0xFF18181B),
        border = Color(0xFF27272A),
        borderStrong = Color(0xFF3F3F46),
        faint = Color(0xFF52525B),
        muted = Color(0xFF71717A),
        secondary = Color(0xFFA1A1AA),
        body = Color(0xFFD4D4D8),
        soft = Color(0xFFE4E4E7),
        text = Color(0xFFF4F4F5),
        fg = Color(0xFFFFFFFF),
        onFg = Color(0xFF000000),
        warn = Color(0xFFF59E0B),
        dangerText = Color(0xFFF87171),
    )

/** Mirrors [DarkColors]; text colors keep about the same contrast against the background. */
val LightColors =
    ZColors(
        isLight = true,
        bg = Color(0xFFFAFAFA),
        surface = Color(0xFFF1F1F3),
        sheet = Color(0xFFFFFFFF),
        sheetBorder = Color(0xFFE4E4E7),
        field = Color(0xFFF4F4F5),
        bar = Color(0xFFF4F4F5),
        scrim = Color(0x7318181B),
        well = Color(0xFFF4F4F5),
        fill = Color(0xFFEBEBEE),
        border = Color(0xFFD4D4D8),
        borderStrong = Color(0xFFA1A1AA),
        faint = Color(0xFFA1A1AA),
        muted = Color(0xFF71717A),
        secondary = Color(0xFF52525B),
        body = Color(0xFF3F3F46),
        soft = Color(0xFF27272A),
        text = Color(0xFF18181B),
        fg = Color(0xFF09090B),
        onFg = Color(0xFFFFFFFF),
        warn = Color(0xFFB45309),
        dangerText = Color(0xFFDC2626),
    )

val LocalZColors = staticCompositionLocalOf { DarkColors }

/** The current palette, read by role. Accent colors come from the user's pick (see UiPrefs). */
object Z {
    private val c: ZColors
        @Composable @ReadOnlyComposable get() = LocalZColors.current

    val isLight: Boolean
        @Composable @ReadOnlyComposable get() = c.isLight

    val bg: Color
        @Composable @ReadOnlyComposable get() = c.bg

    val surface: Color
        @Composable @ReadOnlyComposable get() = c.surface

    val sheet: Color
        @Composable @ReadOnlyComposable get() = c.sheet

    val sheetBorder: Color
        @Composable @ReadOnlyComposable get() = c.sheetBorder

    val field: Color
        @Composable @ReadOnlyComposable get() = c.field

    val bar: Color
        @Composable @ReadOnlyComposable get() = c.bar

    val scrim: Color
        @Composable @ReadOnlyComposable get() = c.scrim

    val well: Color
        @Composable @ReadOnlyComposable get() = c.well

    val fill: Color
        @Composable @ReadOnlyComposable get() = c.fill

    val border: Color
        @Composable @ReadOnlyComposable get() = c.border

    val borderStrong: Color
        @Composable @ReadOnlyComposable get() = c.borderStrong

    val faint: Color
        @Composable @ReadOnlyComposable get() = c.faint

    val muted: Color
        @Composable @ReadOnlyComposable get() = c.muted

    val secondary: Color
        @Composable @ReadOnlyComposable get() = c.secondary

    val body: Color
        @Composable @ReadOnlyComposable get() = c.body

    val soft: Color
        @Composable @ReadOnlyComposable get() = c.soft

    val text: Color
        @Composable @ReadOnlyComposable get() = c.text

    val fg: Color
        @Composable @ReadOnlyComposable get() = c.fg

    val onFg: Color
        @Composable @ReadOnlyComposable get() = c.onFg

    val warn: Color
        @Composable @ReadOnlyComposable get() = c.warn

    val dangerText: Color
        @Composable @ReadOnlyComposable get() = c.dangerText

    /** Destructive confirm button, with [onDanger] text, in both themes. */
    val danger = Color(0xFFDC2626)
    val onDanger = Color(0xFFFFFFFF)

    /** Accent fill: checkbox, status dot, confirm buttons. Getters read Compose state. */
    val accent: Color
        get() = UiPrefs.accent.main

    /** Pressed accent, the end of the swipe gradient. */
    val accentDark: Color
        get() = UiPrefs.accent.dark

    /** Accent for active text and icons: lighter on black, darker on white (contrast AA). */
    val accentText: Color
        @Composable
        @ReadOnlyComposable
        get() = if (c.isLight) UiPrefs.accent.ink else UiPrefs.accent.light

    /** Text and icons on the accent fill: black reads on every accent. */
    val onAccent = Color(0xFF000000)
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
@Composable
@ReadOnlyComposable
fun mono(size: Int = 11, color: Color = Z.muted, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Mono, fontSize = size.sp, color = color, fontWeight = weight)

@Composable
@ReadOnlyComposable
fun sans(size: Int = 15, color: Color = Z.text, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, color = color, fontWeight = weight)

/** [light] picks the palette; see [org.oxycblt.auxio.compose.ThemeMode]. */
@Composable
fun ZTheme(light: Boolean = false, content: @Composable () -> Unit) {
    val colors = if (light) LightColors else DarkColors
    val scheme =
        if (light) {
            lightColorScheme(
                primary = colors.fg,
                onPrimary = colors.onFg,
                secondary = Z.accent,
                background = colors.bg,
                surface = colors.bg,
                onBackground = colors.fg,
                onSurface = colors.fg,
            )
        } else {
            darkColorScheme(
                primary = colors.fg,
                onPrimary = colors.onFg,
                secondary = Z.accent,
                background = colors.bg,
                surface = colors.bg,
                onBackground = colors.fg,
                onSurface = colors.fg,
            )
        }
    CompositionLocalProvider(LocalZColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Always the dark palette, whatever the theme: the shelf mode (night, OLED). */
@Composable
fun ZDark(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalZColors provides DarkColors) {
        MaterialTheme(
            colorScheme =
                darkColorScheme(
                    primary = DarkColors.fg,
                    onPrimary = DarkColors.onFg,
                    secondary = Z.accent,
                    background = DarkColors.bg,
                    surface = DarkColors.bg,
                    onBackground = DarkColors.fg,
                    onSurface = DarkColors.fg,
                ),
            content = content,
        )
    }
}
