/*
 * Copyright (c) 2026 wdlctrl
 * AlbumCover.kt is part of akoue, a fork of Auxio.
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

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.oxycblt.auxio.R
import org.oxycblt.auxio.edit.TagEditor
import org.oxycblt.auxio.image.scaledJpeg
import org.oxycblt.musikr.Album
import org.oxycblt.musikr.Song

/** Embeds a picked image as the cover of every file of an album. */
@HiltViewModel
class AlbumCoverViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val editor: TagEditor,
    private val imageLoader: ImageLoader,
) : ViewModel() {
    private val _state = MutableStateFlow<EditState>(EditState.Idle)
    val state: StateFlow<EditState> = _state

    private var pending: Pair<List<Song>, ByteArray>? = null

    fun pick(album: Album, uri: Uri) {
        _state.value = EditState.Saving
        viewModelScope.launch {
            val jpeg = scaledJpeg(context, imageLoader, uri, MAX_SIZE)
            if (jpeg == null) {
                _state.value = EditState.Error(context.getString(R.string.ak_b_cover_failed))
                return@launch
            }
            pending = album.songs.toList() to jpeg
            run(askConsent = true)
        }
    }

    /** The user answered Android's permission dialog. */
    fun consentResult(granted: Boolean) {
        if (granted) run(askConsent = false)
        else {
            pending = null
            _state.value = EditState.Error(context.getString(R.string.ak_a_write_permission_denied))
        }
    }

    fun reset() {
        _state.value = EditState.Idle
    }

    private fun run(askConsent: Boolean) {
        val (songs, jpeg) = pending ?: return
        _state.value = EditState.Saving
        viewModelScope.launch {
            val result = editor.writeCover(songs, jpeg, askConsent = askConsent)
            if (result !is TagEditor.Result.NeedsConsent) pending = null
            _state.value =
                when (result) {
                    TagEditor.Result.Done -> EditState.Done
                    // Android 10 asks file by file, so a second request can come after a "yes".
                    is TagEditor.Result.NeedsConsent -> EditState.Consent(result.sender)
                    is TagEditor.Result.Failed -> EditState.Error(result.reason)
                }
        }
    }

    private companion object {
        /** Big enough for a car or TV screen, small enough not to bloat every file. */
        const val MAX_SIZE = 1000
    }
}

/** "[change cover]" button for the album screen: pick an image, embed it in every track. */
@Composable
fun AlbumCoverButton(album: Album) {
    val context = LocalContext.current
    val app = LocalAppState.current
    val vm: AlbumCoverViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            if (uri != null) vm.pick(album, uri)
        }
    val consentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            vm.consentResult(it.resultCode == Activity.RESULT_OK)
        }

    LaunchedEffect(state) {
        when (val s = state) {
            is EditState.Consent ->
                consentLauncher.launch(IntentSenderRequest.Builder(s.sender).build())
            EditState.Done -> {
                app.showToast(context.getString(R.string.ak_d_cover_saved))
                vm.reset()
            }
            is EditState.Error -> {
                app.showToast(context.getString(R.string.ak_a_error, s.message))
                vm.reset()
            }
            else -> {}
        }
    }

    val busy = state == EditState.Saving || state is EditState.Consent
    ConsoleButton(
        stringResource(if (busy) R.string.ak_d_saving_cover else R.string.ak_d_change_cover),
        enabled = !busy,
        onClick = {
            picker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
    )
}
