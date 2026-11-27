/*
 * Copyright (c) 2026 wdlctrl
 * TagEditor.kt is part of akoue, a fork of Auxio.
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
package org.oxycblt.auxio.edit

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.oxycblt.auxio.R
import org.oxycblt.auxio.music.MusicRepository
import org.oxycblt.musikr.Music
import org.oxycblt.musikr.Song
import org.oxycblt.musikr.metadata.TagWriter
import timber.log.Timber as L

/**
 * Edits the tags of a song's file.
 *
 * The original is copied to the cache, TagLib edits the copy, and only a copy that TagLib saved and
 * re-read successfully is written back. A backup of the original is restored if writing back fails.
 *
 * Editing tags changes the song UID (unless it has a MusicBrainz ID), and playlists store songs by
 * UID, so after the library reloads the edited song is put back into its playlists, found by path.
 */
@Singleton
class TagEditor
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
) : MusicRepository.UpdateListener {
    sealed interface Result {
        data object Done : Result

        /** Android has to ask the user first; call [write] again after it was granted. */
        data class NeedsConsent(val sender: IntentSender) : Result

        data class Failed(val reason: String) : Result
    }

    private class PendingFix(
        val path: String,
        val oldUid: Music.UID,
        /** Every playlist that had the song, with its full song order before the edit. */
        val playlists: List<Pair<Music.UID, List<Music.UID>>>,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = mutableListOf<PendingFix>()

    init {
        musicRepository.addUpdateListener(this)
    }

    /** Non-null when Android 11+ needs the user's permission before this file can be changed. */
    private fun consentFor(song: Song): IntentSender? {
        val uri = song.uri
        if (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R || uri.authority != MediaStore.AUTHORITY
        ) {
            return null
        }
        val granted =
            context.checkUriPermission(
                uri,
                Process.myPid(),
                Process.myUid(),
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            ) == PackageManager.PERMISSION_GRANTED
        return if (granted) null
        else MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender
    }

    /**
     * @param fields TagLib property names to new values; empty list removes the tag.
     * @param askConsent false when the user already went through [consentFor].
     */
    suspend fun write(
        song: Song,
        fields: Map<String, List<String>>,
        askConsent: Boolean = true,
    ): Result =
        withContext(Dispatchers.IO) {
            if (askConsent)
                consentFor(song)?.let {
                    return@withContext Result.NeedsConsent(it)
                }

            val ext =
                song.path.name?.substringAfterLast('.', "")?.takeIf { it.isNotEmpty() }
                    ?: return@withContext Result.Failed(
                        context.getString(R.string.ak_a_err_no_extension),
                    )
            val dir = File(context.cacheDir, "tagedit").apply { mkdirs() }
            val backup = File(dir, "backup.$ext")
            val work = File(dir, "work.$ext")
            val resolver = context.contentResolver
            try {
                val input =
                    resolver.openInputStream(song.uri)
                        ?: return@withContext Result.Failed(
                            context.getString(R.string.ak_a_err_cant_read),
                        )
                input.use { i -> backup.outputStream().use { i.copyTo(it) } }
                backup.copyTo(work, overwrite = true)

                TagWriter.write(work, fields)?.let {
                    return@withContext Result.Failed(writeError(it))
                }

                val playlists = playlistsWith(song)
                try {
                    writeBack(work, song.uri)
                } catch (e: Exception) {
                    // Opening for write may have failed before touching anything; if not, the
                    // file may be half written, so put the original bytes back.
                    if (e !is SecurityException) runCatching { writeBack(backup, song.uri) }
                    throw e
                }

                synchronized(pending) {
                    pending.add(PendingFix(song.path.resolve(context), song.uid, playlists))
                }
                L.d("Tags written to ${song.path}, reloading library")
                musicRepository.requestIndex(true)
                Result.Done
            } catch (e: SecurityException) {
                if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        e is RecoverableSecurityException
                ) {
                    Result.NeedsConsent(e.userAction.actionIntent.intentSender)
                } else {
                    L.e(e, "No permission to write ${song.uri}")
                    Result.Failed(context.getString(R.string.ak_a_err_no_write_permission))
                }
            } catch (e: Exception) {
                L.e(e, "Unable to write tags to ${song.uri}")
                Result.Failed(e.message ?: context.getString(R.string.ak_a_err_write_failed))
            } finally {
                backup.delete()
                work.delete()
            }
        }

    /** Overwrite [uri] with [src], truncating whatever is left over from a longer original. */
    private fun writeBack(src: File, uri: Uri) {
        val pfd =
            context.contentResolver.openFileDescriptor(uri, "rw")
                ?: error(context.getString(R.string.ak_a_err_cant_open_for_write))
        pfd.use {
            FileOutputStream(it.fileDescriptor).use { out ->
                out.channel.position(0)
                src.inputStream().use { input -> input.copyTo(out) }
                out.flush()
                out.channel.truncate(src.length())
                out.fd.sync()
            }
        }
    }

    private fun playlistsWith(song: Song): List<Pair<Music.UID, List<Music.UID>>> {
        val library = musicRepository.library ?: return emptyList()
        return library.playlists
            .filter { pl -> pl.songs.any { it == song } }
            .map { pl -> pl.uid to pl.songs.map { it.uid } }
    }

    override fun onMusicChanges(changes: MusicRepository.Changes) {
        if (!changes.deviceLibrary) return
        val library = musicRepository.library ?: return
        // One full reindex settles every pending fix: a song that isn't found anymore (moved or
        // deleted meanwhile) has nothing left to re-link, so don't keep it around.
        val fixes = synchronized(pending) { pending.toList().also { pending.clear() } }
        if (fixes.isEmpty()) return

        val byPath = library.songs.associateBy { it.path.resolve(context) }
        val byUid = library.songs.associateBy { it.uid }
        // playlist uid -> new order. Applied one after the other: each rewrite replaces the whole
        // library, so running them in parallel would lose some.
        val rewrites = LinkedHashMap<Music.UID, List<Music.UID>>()
        val replacements = HashMap<Music.UID, Song>()
        for (fix in fixes) {
            val edited = byPath[fix.path] ?: continue
            if (edited.uid == fix.oldUid) continue
            replacements[fix.oldUid] = edited
            for ((playlistUid, order) in fix.playlists) {
                rewrites[playlistUid] = rewrites[playlistUid] ?: order
            }
        }
        if (rewrites.isEmpty()) return
        scope.launch {
            for ((playlistUid, order) in rewrites) {
                val playlist =
                    musicRepository.library?.playlists?.firstOrNull { it.uid == playlistUid }
                        ?: continue
                val songs = order.mapNotNull { uid -> replacements[uid] ?: byUid[uid] }
                L.d("Re-linking edited songs in playlist $playlistUid")
                runCatching { musicRepository.rewritePlaylist(playlist, songs) }
                    .onFailure { L.e(it, "Unable to re-link playlist $playlistUid") }
            }
        }
    }

    /** Turns a [TagWriter] error code into a message for the user. */
    private fun writeError(code: String): String =
        when {
            code == "unsupported" -> context.getString(R.string.ak_err_tag_unsupported)
            code.startsWith("rejected:") ->
                context.getString(R.string.ak_err_tag_rejected, code.removePrefix("rejected:"))
            code == "save_failed" -> context.getString(R.string.ak_err_tag_save_failed)
            code == "unreadable" -> context.getString(R.string.ak_err_tag_unreadable)
            else -> code
        }
}
