/*
 * Copyright (c) 2026 wdlctrl
 * TagWriter.kt is part of akoue, a fork of Auxio.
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

package org.oxycblt.musikr.metadata

import java.io.File

/**
 * Writes tags with TagLib. Only works on a real file (the caller copies documents to a temporary
 * file first). Blocking: call it off the main thread.
 */
object TagWriter {
    /**
     * @param fields TagLib property names (TITLE, ARTIST, ALBUM, ALBUMARTIST, DATE, TRACKNUMBER,
     *   DISCNUMBER, GENRE, MUSICBRAINZ_TRACKID...) to their new values. An empty list removes the
     *   tag; properties not mentioned are left untouched.
     * @param cover New front cover, or null to keep the current one.
     * @return null on success, otherwise a description of the error.
     */
    fun write(
        file: File,
        fields: Map<String, List<String>>,
        cover: ByteArray? = null,
        coverMime: String? = null,
    ): String? {
        val keys = fields.keys.toTypedArray()
        val values = keys.map { fields.getValue(it).toTypedArray() }.toTypedArray()
        return TagLibJNI.writeNative(file.absolutePath, keys, values, cover, coverMime ?: "image/jpeg")
    }
}
