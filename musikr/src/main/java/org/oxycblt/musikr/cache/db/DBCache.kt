/*
 * Copyright (c) 2025 Auxio Project
 * DBCache.kt is part of Auxio.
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

package org.oxycblt.musikr.cache.db

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.oxycblt.musikr.cache.Audio
import org.oxycblt.musikr.cache.Cache
import org.oxycblt.musikr.cache.CacheResult
import org.oxycblt.musikr.cache.CachedFile
import org.oxycblt.musikr.cache.MutableCache
import org.oxycblt.musikr.fs.AddedMs
import org.oxycblt.musikr.fs.Components
import org.oxycblt.musikr.fs.File
import org.oxycblt.musikr.fs.Path
import org.oxycblt.musikr.fs.Volume
import org.oxycblt.musikr.fs.path.VolumeManager
import org.oxycblt.musikr.metadata.Properties
import org.oxycblt.musikr.tag.parse.ParsedTags

/**
 * An immutable [Cache] backed by an internal Room database.
 *
 * Create an instance with [from].
 */
class DBCache
private constructor(
    private val readDao: CacheReadDao,
    private val volumeManager: VolumeManager?,
) : Cache {
    private var mapping: MutableMap<Uri, CachedFileData>? = null
    private val mappingLock = Mutex()

    private suspend fun loadMapping(): MutableMap<Uri, CachedFileData> =
        mapping
            ?: readDao
                .selectAllSongs()
                .associateByTo(mutableMapOf()) { it.uri }
                .also { mapping = it }

    override suspend fun read(file: File): CacheResult {
        val dbSong =
            mappingLock.withLock { loadMapping()[file.uri] } ?: return CacheResult.Miss(file)
        if (dbSong.modifiedMs != file.modifiedMs) {
            return CacheResult.Stale(file, dbSong.addedMs)
        }
        return CacheResult.Hit(dbSong.toCachedFile(file))
    }

    override suspend fun readAll(): List<CachedFile>? {
        val volumes = VolumeCodec(volumeManager ?: return null)
        val rows = mappingLock.withLock { loadMapping().values.toList() }
        val files = ArrayList<CachedFile>(rows.size)
        for (row in rows) {
            // Rows without a mime type are files that turned out not to be audio.
            if (row.mimeType == null) continue
            val volumeId = row.volume ?: return null
            val components = row.pathComponents ?: return null
            val size = row.size ?: return null
            val fileMimeType = row.fileMimeType ?: return null
            // The volume may be gone (SD card removed): its songs would not be indexed either.
            val volume = volumes.decode(volumeId) ?: continue
            val file =
                File(
                    uri = row.uri,
                    path = Path(volume, Components.parseUnix(components)),
                    addedMs = KnownAddedMs(row.addedMs),
                    modifiedMs = row.modifiedMs,
                    mimeType = fileMimeType,
                    size = size,
                    parent = null,
                )
            files.add(row.toCachedFile(file))
        }
        return files.ifEmpty { null }
    }

    /** True if the stored row for [file] is missing or describes a different location. */
    internal suspend fun needsLocationUpdate(file: File): Boolean {
        val row = mappingLock.withLock { loadMapping()[file.uri] } ?: return true
        return row.volume != VolumeCodec.encode(file.path.volume) ||
            row.pathComponents != file.path.components.unixString ||
            row.size != file.size ||
            row.fileMimeType != file.mimeType
    }

    /** Keep the in-memory copy in step with what was written to the database. */
    internal suspend fun remember(rows: List<CachedFileData>) {
        mappingLock.withLock {
            val current = mapping ?: return
            for (row in rows) current[row.uri] = row
        }
    }

    internal suspend fun retain(uris: Set<String>) {
        mappingLock.withLock { mapping?.keys?.retainAll { it.toString() in uris } }
    }

    companion object {
        /**
         * Create a new instance of [DBCache] from the given [context].
         *
         * This instance should be a singleton, since it implicitly holds a Room database. As a
         * result, you should only create EITHER a [DBCache] or a [MutableDBCache].
         *
         * @param context The context to use to create the Room database.
         * @return A new instance of [DBCache].
         */
        fun from(context: Context) =
            from(CacheDatabase.from(context), VolumeManager.from(context.applicationContext))

        internal fun from(db: CacheDatabase, volumeManager: VolumeManager? = null) =
            DBCache(db.readDao(), volumeManager)

        internal fun from(readDao: CacheReadDao) = DBCache(readDao, null)
    }
}

/**
 * A mutable [Cache] backed by an internal Room database.
 *
 * Create an instance with [from].
 */
class MutableDBCache
private constructor(private val inner: DBCache, private val writeDao: CacheWriteDao) :
    MutableCache {
    override suspend fun read(file: File) = inner.read(file)

    override suspend fun readAll() = inner.readAll()

    override suspend fun write(cachedFile: CachedFile) {
        val row = cachedFile.toDbData()
        writeDao.updateSong(row)
        inner.remember(listOf(row))
    }

    override suspend fun writeAll(cachedFiles: List<CachedFile>) {
        for (chunk in cachedFiles.chunked(BATCH_SIZE)) {
            val rows = chunk.map { it.toDbData() }
            writeDao.updateSongs(rows)
            inner.remember(rows)
        }
    }

    override suspend fun cleanup(excluding: List<CachedFile>) {
        // Rows written before file locations were stored (or for files that moved without
        // changing) are filled in here, so the next start can load from the cache alone.
        val outdated = excluding.filter { it.audio != null && inner.needsLocationUpdate(it.file) }
        if (outdated.isNotEmpty()) {
            writeAll(outdated)
        }
        val uris = excluding.mapTo(mutableSetOf()) { it.file.uri.toString() }
        writeDao.deleteExcludingUris(uris)
        inner.retain(uris)
    }

    companion object {
        /**
         * Create a new instance of [MutableDBCache] from the given [context].
         *
         * This instance should be a singleton, since it implicitly holds a Room database. As a
         * result, you should only create EITHER a [DBCache] or a [MutableDBCache].
         *
         * @param context The context to use to create the Room database.
         * @return A new instance of [MutableDBCache].
         */
        fun from(context: Context): MutableDBCache {
            val db = CacheDatabase.from(context)
            return MutableDBCache(
                DBCache.from(db, VolumeManager.from(context.applicationContext)),
                db.writeDao(),
            )
        }

        internal fun from(inner: DBCache, writeDao: CacheWriteDao) = MutableDBCache(inner, writeDao)

        private const val BATCH_SIZE = 500
    }
}

private class KnownAddedMs(private val ms: Long) : AddedMs {
    override suspend fun resolve() = ms
}

/** Turns a [Volume] into a string that survives a restart, and back. */
private class VolumeCodec(private val volumeManager: VolumeManager) {
    private val volumes by lazy { volumeManager.getVolumes() }

    fun decode(id: String): Volume? =
        when {
            id == INTERNAL ->
                volumes.firstOrNull { it is Volume.Internal } ?: volumeManager.getInternalVolume()
            id.startsWith(EXTERNAL) -> {
                val uuid = id.removePrefix(EXTERNAL)
                volumes.firstOrNull { it is Volume.External && it.id == uuid }
            }
            id.startsWith(THIRD_PARTY) -> Volume.ThirdParty(Uri.parse(id.removePrefix(THIRD_PARTY)))
            else -> null
        }

    companion object {
        private const val INTERNAL = "internal"
        private const val EXTERNAL = "external:"
        private const val THIRD_PARTY = "uri:"

        fun encode(volume: Volume): String? =
            when (volume) {
                is Volume.Internal -> INTERNAL
                is Volume.External -> volume.id?.let { EXTERNAL + it }
                is Volume.ThirdParty -> THIRD_PARTY + volume.uri
            }
    }
}

private fun CachedFileData.toCachedFile(file: File) =
    CachedFile(
        file,
        mimeType?.let {
            Audio(
                Properties(mimeType, durationMs!!, bitrateKbps!!, sampleRateHz!!),
                ParsedTags(
                    musicBrainzId = musicBrainzId,
                    name = name,
                    sortName = sortName,
                    durationMs = durationMs,
                    track = track,
                    disc = disc,
                    subtitle = subtitle,
                    date = date,
                    albumMusicBrainzId = albumMusicBrainzId,
                    albumName = albumName,
                    albumSortName = albumSortName,
                    releaseTypes = releaseTypes!!,
                    artistMusicBrainzIds = artistMusicBrainzIds!!,
                    artistNames = artistNames!!,
                    artistSortNames = artistSortNames!!,
                    albumArtistMusicBrainzIds = albumArtistMusicBrainzIds!!,
                    albumArtistNames = albumArtistNames!!,
                    albumArtistSortNames = albumArtistSortNames!!,
                    genreNames = genreNames!!,
                    replayGainTrackAdjustment = replayGainTrackAdjustment,
                    replayGainAlbumAdjustment = replayGainAlbumAdjustment,
                ),
                coverId = coverId,
            )
        },
        addedMs = addedMs,
    )

private fun CachedFile.toDbData() =
    CachedFileData(
        uri = file.uri,
        modifiedMs = file.modifiedMs,
        addedMs = addedMs,
        mimeType = audio?.properties?.mimeType,
        durationMs = audio?.properties?.durationMs,
        bitrateKbps = audio?.properties?.bitrateKbps,
        sampleRateHz = audio?.properties?.sampleRateHz,
        musicBrainzId = audio?.tags?.musicBrainzId,
        name = audio?.tags?.name,
        sortName = audio?.tags?.sortName,
        track = audio?.tags?.track,
        disc = audio?.tags?.disc,
        subtitle = audio?.tags?.subtitle,
        date = audio?.tags?.date,
        albumMusicBrainzId = audio?.tags?.albumMusicBrainzId,
        albumName = audio?.tags?.albumName,
        albumSortName = audio?.tags?.albumSortName,
        releaseTypes = audio?.tags?.releaseTypes,
        artistMusicBrainzIds = audio?.tags?.artistMusicBrainzIds,
        artistNames = audio?.tags?.artistNames,
        artistSortNames = audio?.tags?.artistSortNames,
        albumArtistMusicBrainzIds = audio?.tags?.albumArtistMusicBrainzIds,
        albumArtistNames = audio?.tags?.albumArtistNames,
        albumArtistSortNames = audio?.tags?.albumArtistSortNames,
        genreNames = audio?.tags?.genreNames,
        replayGainTrackAdjustment = audio?.tags?.replayGainTrackAdjustment,
        replayGainAlbumAdjustment = audio?.tags?.replayGainAlbumAdjustment,
        coverId = audio?.coverId,
        volume = VolumeCodec.encode(file.path.volume),
        pathComponents = file.path.components.unixString,
        size = file.size,
        fileMimeType = file.mimeType,
    )
