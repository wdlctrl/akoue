/*
 * Copyright (c) 2026 wdlctrl
 * SongDeleter.kt is part of akoue, a fork of Auxio.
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

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.oxycblt.auxio.R
import org.oxycblt.musikr.Song
import timber.log.Timber as L

sealed interface DeleteResult {
    data object Done : DeleteResult

    /** The system has to ask the user first. If [retry], call [SongDeleter.delete] again after. */
    data class NeedsConsent(val sender: IntentSender, val retry: Boolean) : DeleteResult

    data class Failed(val reason: String) : DeleteResult
}

object SongDeleter {
    /**
     * Runs the deletion off the main thread: on SAF and older Androids it is blocking disk work.
     */
    suspend fun delete(context: Context, song: Song): DeleteResult =
        withContext(Dispatchers.IO) { deleteBlocking(context, song) }

    private fun deleteBlocking(context: Context, song: Song): DeleteResult {
        val resolver = context.contentResolver
        val uri = song.uri
        return try {
            when {
                uri.authority == MediaStore.AUTHORITY ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        DeleteResult.NeedsConsent(
                            MediaStore.createDeleteRequest(resolver, listOf(uri)).intentSender,
                            retry = false,
                        )
                    } else if (resolver.delete(uri, null, null) > 0) {
                        DeleteResult.Done
                    } else {
                        DeleteResult.Failed(context.getString(R.string.ak_a_err_not_deleted))
                    }
                DocumentsContract.isDocumentUri(context, uri) ->
                    if (DocumentsContract.deleteDocument(resolver, uri)) DeleteResult.Done
                    else DeleteResult.Failed(context.getString(R.string.ak_a_err_not_deleted))
                else ->
                    DeleteResult.Failed(context.getString(R.string.ak_a_err_unsupported_location))
            }
        } catch (e: SecurityException) {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException
            ) {
                DeleteResult.NeedsConsent(e.userAction.actionIntent.intentSender, retry = true)
            } else {
                L.e(e, "No permission to delete $uri")
                DeleteResult.Failed(context.getString(R.string.ak_a_err_no_delete_permission))
            }
        } catch (e: Exception) {
            L.e(e, "Unable to delete $uri")
            DeleteResult.Failed(context.getString(R.string.ak_a_err_delete_failed))
        }
    }
}
