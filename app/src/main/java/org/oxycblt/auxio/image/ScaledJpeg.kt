/*
 * Copyright (c) 2026 wdlctrl
 * ScaledJpeg.kt is part of akoue, a fork of Auxio.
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
package org.oxycblt.auxio.image

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber as L

/**
 * Decode the image at [uri] (any format Android reads, EXIF rotation applied), shrink it so the
 * smaller side is at most [maxSize] px and encode it as JPEG. Null if it can't be read.
 */
suspend fun scaledJpeg(
    context: Context,
    imageLoader: ImageLoader,
    uri: Uri,
    maxSize: Int,
    quality: Int = 90,
): ByteArray? =
    withContext(Dispatchers.IO) {
        try {
            val request =
                ImageRequest.Builder(context).data(uri).size(maxSize).allowHardware(false).build()
            val bitmap =
                (imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()
                    ?: return@withContext null
            ByteArrayOutputStream().use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)
                it.toByteArray()
            }
        } catch (e: Exception) {
            L.e(e, "Unable to read image $uri")
            null
        }
    }
