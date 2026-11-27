/*
 * Copyright (c) 2026 wdlctrl
 * WidgetArt.kt is part of akoue, a fork of Auxio.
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
package org.oxycblt.auxio.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.res.ResourcesCompat
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.artistLabel
import org.oxycblt.auxio.compose.codeFor
import org.oxycblt.musikr.Song

private const val ART_SIZE = 256

/**
 * The widget version of the app's generated artwork, for songs without an embedded cover: dark
 * square, two faint rings in the corner, a white bar and the typographic code ("RH—01").
 */
internal fun generatedCover(context: Context, song: Song): Bitmap {
    val s = ART_SIZE.toFloat()
    val bitmap = Bitmap.createBitmap(ART_SIZE, ART_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.color = 0xFF0C0C0E.toInt()
    canvas.drawRoundRect(RectF(0f, 0f, s, s), s * 0.08f, s * 0.08f, paint)

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = s / 128f
    paint.color = 0x9927272A.toInt()
    canvas.drawCircle(s * 0.8f, s * 0.19f, s * 0.35f, paint)
    paint.color = 0x663F3F46
    canvas.drawCircle(s * 0.83f, s * 0.19f, s * 0.25f, paint)

    paint.style = Paint.Style.FILL
    val margin = s * 0.11f
    val textSize = s * 0.17f
    val baseline = s - margin
    paint.color = 0xFFFFFFFF.toInt()
    canvas.drawRect(
        margin,
        baseline - textSize - s * 0.08f,
        margin + s * 0.16f,
        baseline - textSize - s * 0.07f,
        paint,
    )

    paint.color = 0xFFE4E4E7.toInt()
    paint.textSize = textSize
    paint.typeface = runCatching { ResourcesCompat.getFont(context, R.font.inter_200) }.getOrNull()
    canvas.drawText(codeFor(song.artistLabel(context), song.track), margin, baseline, paint)
    return bitmap
}
