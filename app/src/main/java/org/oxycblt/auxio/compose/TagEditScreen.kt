/*
 * Copyright (c) 2026 wdlctrl
 * TagEditScreen.kt is part of akoue, a fork of Auxio.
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
import android.content.IntentSender
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Inter
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.auxio.edit.TagEditor
import org.oxycblt.musikr.Song
import org.oxycblt.musikr.tag.Name

/** An editable tag: label shown in the UI, TagLib property, whether ";" splits multiple values. */
enum class TagField(
    @StringRes val label: Int,
    val key: String,
    val multi: Boolean = false,
    val numeric: Boolean = false,
) {
    TITLE(R.string.ak_a_field_title, "TITLE"),
    ARTIST(R.string.ak_a_field_artists, "ARTIST", multi = true),
    ALBUM(R.string.ak_a_field_album, "ALBUM"),
    ALBUM_ARTIST(R.string.ak_a_field_album_artists, "ALBUMARTIST", multi = true),
    DATE(R.string.ak_a_field_date, "DATE"),
    TRACK(R.string.ak_a_field_track, "TRACKNUMBER", numeric = true),
    DISC(R.string.ak_a_field_disc, "DISCNUMBER", numeric = true),
    GENRE(R.string.ak_a_field_genre, "GENRE", multi = true),
}

/** Values as currently known by the library, used to prefill the form. */
fun Song.tagValues(): Map<TagField, String> {
    fun Name.rawOrEmpty() = (this as? Name.Known)?.raw ?: ""
    return mapOf(
        TagField.TITLE to name.raw,
        TagField.ARTIST to
            artists.map { it.name.rawOrEmpty() }.filter { it.isNotEmpty() }.joinToString("; "),
        TagField.ALBUM to album.name.rawOrEmpty(),
        TagField.ALBUM_ARTIST to
            album.artists
                .map { it.name.rawOrEmpty() }
                .filter { it.isNotEmpty() }
                .joinToString("; "),
        TagField.DATE to (date?.toString() ?: ""),
        TagField.TRACK to (track?.toString() ?: ""),
        TagField.DISC to (disc?.number?.toString() ?: ""),
        TagField.GENRE to
            genres.map { it.name.rawOrEmpty() }.filter { it.isNotEmpty() }.joinToString("; "),
    )
}

/** Turn changed form values into TagLib properties. */
fun tagChanges(
    initial: Map<TagField, String>,
    current: Map<TagField, String>,
): Map<String, List<String>> =
    TagField.entries
        .filter { (current[it] ?: "").trim() != (initial[it] ?: "").trim() }
        .associate { field ->
            val raw = (current[field] ?: "").trim()
            val values =
                if (field.multi) raw.split(';').map { it.trim() }.filter { it.isNotEmpty() }
                else listOf(raw).filter { it.isNotEmpty() }
            field.key to values
        }

sealed interface EditState {
    data object Idle : EditState

    data object Saving : EditState

    data class Consent(val sender: IntentSender) : EditState

    data object Done : EditState

    data class Error(val message: String) : EditState
}

@HiltViewModel
class TagEditViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val editor: TagEditor,
) : ViewModel() {
    private val _state = MutableStateFlow<EditState>(EditState.Idle)
    val state: StateFlow<EditState> = _state

    private var pending: Pair<Song, Map<String, List<String>>>? = null

    fun save(song: Song, changes: Map<String, List<String>>) {
        pending = song to changes
        run(askConsent = true)
    }

    /** The user answered Android's permission dialog. */
    fun consentResult(granted: Boolean) {
        if (granted) run(askConsent = false)
        else
            _state.value = EditState.Error(context.getString(R.string.ak_a_write_permission_denied))
    }

    fun reset() {
        pending = null
        _state.value = EditState.Idle
    }

    private fun run(askConsent: Boolean) {
        val (song, changes) = pending ?: return
        _state.value = EditState.Saving
        viewModelScope.launch {
            _state.value =
                when (val r = editor.write(song, changes, askConsent = askConsent)) {
                    TagEditor.Result.Done -> EditState.Done
                    is TagEditor.Result.NeedsConsent ->
                        if (askConsent) EditState.Consent(r.sender)
                        else EditState.Error(context.getString(R.string.ak_a_write_not_allowed))
                    is TagEditor.Result.Failed -> EditState.Error(r.reason)
                }
        }
    }
}

@Composable
fun TagEditScreen(song: Song, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = LocalAppState.current
    val vm: TagEditViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    // The ViewModel is scoped to the activity, so it outlives this screen: clear it on the way
    // out or the next song's editor would open with this one's result.
    DisposableEffect(song) { onDispose { vm.reset() } }

    val initial = remember(song) { song.tagValues() }
    val values = remember(song) { mutableStateMapOf<TagField, String>().apply { putAll(initial) } }
    val changes = tagChanges(initial, values)

    val consentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            vm.consentResult(it.resultCode == Activity.RESULT_OK)
        }

    LaunchedEffect(state) {
        when (val s = state) {
            is EditState.Consent ->
                consentLauncher.launch(IntentSenderRequest.Builder(s.sender).build())
            EditState.Done -> {
                app.showToast(context.getString(R.string.ak_a_tags_saved))
                vm.reset()
                onClose()
            }
            else -> {}
        }
    }

    Column(
        Modifier.fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 140.dp),
    ) {
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Back, onClick = onClose, size = 36, iconSize = 20, tint = Z.Zinc400)
            ConsoleLabel(
                stringResource(R.string.ak_a_edit_header, song.format.shortName()),
                Modifier.padding(start = 4.dp),
            )
        }
        Text(
            "tags",
            fontFamily = Inter,
            fontWeight = FontWeight.ExtraLight,
            fontSize = 53.sp,
            letterSpacing = (-2).sp,
            color = Z.White,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            song.path.resolve(context),
            style = mono(11, Z.Zinc600),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, bottom = 18.dp),
        )

        TagField.entries.forEach { field ->
            TagInput(
                field = field,
                value = values[field] ?: "",
                changed = (values[field] ?: "").trim() != (initial[field] ?: "").trim(),
                enabled = state !is EditState.Saving,
                onChange = { values[field] = it },
            )
        }
        Text(
            stringResource(R.string.ak_a_edit_hint),
            style = mono(10, Z.Zinc600),
            modifier = Modifier.padding(top = 2.dp),
        )

        (state as? EditState.Error)?.let {
            Text(
                stringResource(R.string.ak_a_error, it.message),
                style = mono(12, Z.Amber),
                modifier = Modifier.padding(top = 16.dp),
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 20.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.ak_a_cancel),
                style = mono(12, Z.Zinc400),
                modifier = Modifier.clickable(onClick = onClose).padding(12.dp),
            )
            val canSave = changes.isNotEmpty() && state !is EditState.Saving
            Text(
                when {
                    state is EditState.Saving -> stringResource(R.string.ak_a_saving)
                    changes.isEmpty() -> stringResource(R.string.ak_a_nothing_changed)
                    else -> stringResource(R.string.ak_a_write_to_file, changes.size)
                },
                style = mono(12, Z.Bg, FontWeight.Medium),
                modifier =
                    Modifier.background(
                            if (canSave) Z.Accent else Z.Zinc700,
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { if (canSave) vm.save(song, changes) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun TagInput(
    field: TagField,
    value: String,
    changed: Boolean,
    enabled: Boolean,
    onChange: (String) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.padding(bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(field.label).uppercase(),
                style = mono(10, Z.Zinc500).copy(letterSpacing = 1.sp),
            )
            if (changed) {
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.ak_a_changed), style = mono(10, Z.AccentLight))
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth()
                .background(Z.Field, shape)
                .border(
                    1.dp,
                    when {
                        focused -> Z.Zinc500
                        changed -> Z.Accent.copy(alpha = 0.5f)
                        else -> Z.Zinc800
                    },
                    shape,
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                enabled = enabled,
                singleLine = true,
                textStyle = sans(15, Z.White),
                cursorBrush = SolidColor(Z.AccentLight),
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType =
                            if (field.numeric) KeyboardType.Number else KeyboardType.Text,
                    ),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            )
        }
    }
}
