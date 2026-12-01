/*
 * Copyright (c) 2026 wdlctrl
 * PlaylistCovers.kt is part of akoue, a fork of Auxio.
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

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import coil3.ImageLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.oxycblt.auxio.image.scaledJpeg
import org.oxycblt.musikr.Music
import org.oxycblt.musikr.Playlist
import timber.log.Timber as L

/**
 * Cover images the user picked for playlists. Each one is a downscaled JPEG copy in the app's
 * private storage, named after the playlist UID (which survives renames) plus a timestamp, so a new
 * image never hits a stale cache entry.
 */
@Singleton
class PlaylistCovers
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val imageLoader: ImageLoader,
) {
    private val dir = File(context.filesDir, "playlist_covers")
    private val _files = MutableStateFlow(scan())
    /** Playlist key (see [keyOf]) to its cover file. */
    val files: StateFlow<Map<String, File>> = _files

    /** Copy the image at [uri] as the cover of [playlist]. Returns false if it can't be read. */
    suspend fun set(playlist: Playlist, uri: Uri): Boolean {
        val jpeg = scaledJpeg(context, imageLoader, uri, MAX_SIZE) ?: return false
        return withContext(Dispatchers.IO) {
            try {
                dir.mkdirs()
                val key = keyOf(playlist.uid)
                val file = File(dir, "${key}_${System.currentTimeMillis()}.jpg")
                file.writeBytes(jpeg)
                _files.value[key]?.delete()
                _files.value = _files.value + (key to file)
                true
            } catch (e: Exception) {
                L.e(e, "Unable to save playlist cover")
                false
            }
        }
    }

    fun clear(playlist: Playlist) {
        val key = keyOf(playlist.uid)
        val file = _files.value[key] ?: return
        file.delete()
        _files.value = _files.value - key
    }

    private fun scan(): Map<String, File> {
        val found = dir.listFiles { f -> f.name.endsWith(".jpg") } ?: return emptyMap()
        // Keep the newest file per playlist; anything older is a leftover from a crash.
        return found
            .groupBy { it.name.substringBeforeLast('_') }
            .mapValues { (_, files) ->
                val sorted = files.sortedByDescending { it.name }
                sorted.drop(1).forEach { it.delete() }
                sorted.first()
            }
    }

    companion object {
        private const val MAX_SIZE = 1024

        fun keyOf(uid: Music.UID): String = uid.toString().replace(Regex("[^A-Za-z0-9.-]"), "-")
    }
}

/** Custom playlist covers, keyed by [PlaylistCovers.keyOf]. */
val LocalPlaylistCovers = compositionLocalOf<Map<String, File>> { emptyMap() }

/** The cover the user picked for this playlist, or null. */
@Composable
fun Playlist.customCover(): File? = LocalPlaylistCovers.current[PlaylistCovers.keyOf(uid)]

/** What to show as this playlist's art: the picked cover, else the most common song cover. */
@Composable fun Playlist.artwork(): Any? = customCover() ?: covers.prominent()
