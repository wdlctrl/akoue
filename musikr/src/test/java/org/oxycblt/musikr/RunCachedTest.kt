/*
 * Copyright (c) 2026 wdlctrl
 * RunCachedTest.kt is part of akoue, a fork of Auxio.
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
package org.oxycblt.musikr

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.oxycblt.musikr.cache.Audio
import org.oxycblt.musikr.cache.CachedFile
import org.oxycblt.musikr.cache.db.CacheDatabase
import org.oxycblt.musikr.cache.db.DBCache
import org.oxycblt.musikr.cache.db.MutableDBCache
import org.oxycblt.musikr.covers.Cover
import org.oxycblt.musikr.covers.CoverResult
import org.oxycblt.musikr.covers.MutableCovers
import org.oxycblt.musikr.fs.AddedMs
import org.oxycblt.musikr.fs.Components
import org.oxycblt.musikr.fs.FS
import org.oxycblt.musikr.fs.File
import org.oxycblt.musikr.fs.Path
import org.oxycblt.musikr.fs.Volume
import org.oxycblt.musikr.fs.path.VolumeManager
import org.oxycblt.musikr.metadata.Metadata
import org.oxycblt.musikr.metadata.Properties
import org.oxycblt.musikr.playlist.PlaylistFile
import org.oxycblt.musikr.playlist.SongPointer
import org.oxycblt.musikr.playlist.db.StoredPlaylists
import org.oxycblt.musikr.tag.interpret.Naming
import org.oxycblt.musikr.tag.interpret.Separators
import org.oxycblt.musikr.tag.parse.ParsedTags
import org.robolectric.RobolectricTestRunner

/** The library shown at startup must be the same one the real index arrives at. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RunCachedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val volume = Volume.ThirdParty(Uri.parse("content://volume"))

    @Before fun setUp() = Dispatchers.setMain(Dispatchers.Default)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun runCached_matchesRun() = runBlocking {
        val files = library(600)
        val storedPlaylists = mockk<StoredPlaylists>()
        coEvery { storedPlaylists.read() } returns emptyList()
        writeCache().writeAll(files)

        val cached = musikr(files, storedPlaylists).runCached()?.library
        assertNotNull(cached)
        val full = musikr(files, storedPlaylists).run().library

        assertEquals(600, full.songs.size)
        assertEquals(full.songs, cached!!.songs)
        assertEquals(full.albums, cached.albums)
        assertEquals(full.artists, cached.artists)
        assertEquals(full.genres, cached.genres)

        // Playlists point at songs by UID.
        val picked = full.songs.take(5)
        coEvery { storedPlaylists.read() } returns
            listOf(
                PlaylistFile("Mix", picked.map { SongPointer.UID(it.uid) }, mockk(relaxed = true)),
            )
        val withPlaylist = musikr(files, storedPlaylists).runCached()!!.library
        assertEquals(picked, withPlaylist.playlists.single().songs)
    }

    private fun writeCache(): MutableDBCache {
        val volumeManager = mockk<VolumeManager>()
        every { volumeManager.getVolumes() } returns emptyList()
        val db = CacheDatabase.from(context)
        return MutableDBCache.from(DBCache.from(db, volumeManager), db.writeDao())
    }

    private fun musikr(files: List<CachedFile>, storedPlaylists: StoredPlaylists) =
        Musikr.new(
            context,
            Config(
                FakeFS(files.map { it.file }),
                // A new cache each time, like a new process: nothing is in memory yet.
                Storage(writeCache(), FakeCovers, storedPlaylists),
                Interpretation(Naming.intelligent(), Separators.from(";/")),
            ),
        )

    private fun library(count: Int) =
        (0 until count).map { n ->
            val album = n / 12
            val artist = album / 3
            val file =
                File(
                    uri = Uri.parse("content://media/external/audio/media/$n"),
                    path = Path(volume, Components.parseUnix("Music/Artist $artist/$album/$n.mp3")),
                    addedMs = FakeAddedMs,
                    modifiedMs = n.toLong(),
                    mimeType = "audio/mpeg",
                    size = 1000L + n,
                    parent = null,
                )
            CachedFile(
                file,
                Audio(
                    Properties("audio/mpeg", 200_000, 320, 44100),
                    ParsedTags(
                        durationMs = 200_000,
                        name = if (n % 50 == 0) "Construção, Pt. $n" else "Song Number $n (Live)",
                        track = n % 12 + 1,
                        albumName = "The Album $album",
                        // Some albums lack album artists: those take the merging path in the graph.
                        // One guest per album there, so that which artist wins is never a tie.
                        artistNames =
                            if (album % 5 == 0 && n % 12 != 3) listOf("Artist $artist")
                            else listOf("Artist $artist/Guest ${n % 40}"),
                        albumArtistNames =
                            if (album % 5 == 0) emptyList() else listOf("Artist $artist"),
                        genreNames = listOf(if (n % 3 != 0) "Rock" else "rock; Pop"),
                    ),
                    coverId = "cover $album".takeIf { album % 7 != 0 },
                ),
                addedMs = 1,
            )
        }

    private object FakeAddedMs : AddedMs {
        override suspend fun resolve() = 1L
    }

    private class FakeFS(private val files: List<File>) : FS {
        override suspend fun explore(files: Channel<File>): Deferred<Result<Unit>> {
            this.files.forEach { files.send(it) }
            files.close()
            return CompletableDeferred(Result.success(Unit))
        }

        override fun track() = emptyFlow<Nothing>()
    }

    private data class FakeCover(override val id: String) : Cover {
        override suspend fun open() = null
    }

    private object FakeCovers : MutableCovers<FakeCover> {
        override suspend fun obtain(id: String) = CoverResult.Hit(FakeCover(id))

        override suspend fun create(file: File, metadata: Metadata) = CoverResult.Miss<FakeCover>()

        override suspend fun cleanup(excluding: Collection<Cover>) {}
    }
}
