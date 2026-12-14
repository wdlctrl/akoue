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
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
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
import coil3.ImageLoader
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
import org.oxycblt.auxio.image.scaledJpeg
import org.oxycblt.musikr.Song
import org.oxycblt.musikr.tag.Name

/**
 * An editable tag: label shown in the UI, TagLib property, whether ";" splits multiple values, and
 * whether it only makes sense per track (left out when editing several tracks at once).
 */
enum class TagField(
    @StringRes val label: Int,
    val key: String,
    val multi: Boolean = false,
    val numeric: Boolean = false,
    val perTrack: Boolean = false,
) {
    TITLE(R.string.ak_a_field_title, "TITLE", perTrack = true),
    ARTIST(R.string.ak_a_field_artists, "ARTIST", multi = true),
    ALBUM(R.string.ak_a_field_album, "ALBUM"),
    ALBUM_ARTIST(R.string.ak_a_field_album_artists, "ALBUMARTIST", multi = true),
    DATE(R.string.ak_a_field_date, "DATE"),
    TRACK(R.string.ak_a_field_track, "TRACKNUMBER", numeric = true, perTrack = true),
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

/**
 * The value every song in [songs] shares for each field, or null where they differ ("various" in
 * the form).
 */
fun commonTagValues(songs: List<Song>): Map<TagField, String?> {
    val all = songs.map { it.tagValues() }
    return TagField.entries.associateWith { f -> all.map { it[f] ?: "" }.distinct().singleOrNull() }
}

/**
 * Whether [field] was changed. A field the songs differ in (null in [initial]) counts as changed
 * only once something is typed in it: leaving it empty keeps each song's own value.
 */
fun isTagChanged(
    field: TagField,
    initial: Map<TagField, String?>,
    current: Map<TagField, String>,
): Boolean {
    val now = (current[field] ?: "").trim()
    val before = initial[field] ?: return now.isNotEmpty()
    return now != before.trim()
}

/** Turn changed form values into TagLib properties. */
fun tagChanges(
    initial: Map<TagField, String?>,
    current: Map<TagField, String>,
): Map<String, List<String>> =
    TagField.entries
        .filter { isTagChanged(it, initial, current) }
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
    private val imageLoader: ImageLoader,
) : ViewModel() {
    private val _state = MutableStateFlow<EditState>(EditState.Idle)
    val state: StateFlow<EditState> = _state

    /** The cover change chosen in the form; null keeps each file's cover. */
    private val _picture = MutableStateFlow<TagEditor.Picture?>(null)
    val picture: StateFlow<TagEditor.Picture?> = _picture

    private class Pending(
        val songs: List<Song>,
        val changes: Map<String, List<String>>,
        val picture: TagEditor.Picture?,
    )

    private var pending: Pending? = null

    fun save(songs: List<Song>, changes: Map<String, List<String>>) {
        pending = Pending(songs, changes, _picture.value)
        run(askConsent = true)
    }

    fun pickCover(uri: Uri) {
        viewModelScope.launch {
            val jpeg = scaledJpeg(context, imageLoader, uri, COVER_SIZE)
            if (jpeg == null) {
                _state.value = EditState.Error(context.getString(R.string.ak_b_cover_failed))
            } else {
                _picture.value = TagEditor.Picture.Set(jpeg)
                if (_state.value is EditState.Error) _state.value = EditState.Idle
            }
        }
    }

    fun removeCover() {
        _picture.value = TagEditor.Picture.Remove
    }

    fun keepCover() {
        _picture.value = null
    }

    /** The user answered Android's permission dialog. */
    fun consentResult(granted: Boolean) {
        if (granted) run(askConsent = false)
        else
            _state.value = EditState.Error(context.getString(R.string.ak_a_write_permission_denied))
    }

    fun reset() {
        pending = null
        _picture.value = null
        _state.value = EditState.Idle
    }

    private fun run(askConsent: Boolean) {
        val p = pending ?: return
        _state.value = EditState.Saving
        viewModelScope.launch {
            _state.value =
                when (val r = editor.write(p.songs, p.changes, p.picture, askConsent)) {
                    TagEditor.Result.Done -> EditState.Done
                    is TagEditor.Result.NeedsConsent ->
                        if (askConsent) EditState.Consent(r.sender)
                        else EditState.Error(context.getString(R.string.ak_a_write_not_allowed))
                    is TagEditor.Result.Failed -> EditState.Error(r.reason)
                }
        }
    }

    private companion object {
        /** Same size as the album cover button. */
        const val COVER_SIZE = 1000
    }
}

/** Tag editor for one song or, from the selection bar, several at once. */
@Composable
fun TagEditScreen(songs: List<Song>, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = LocalAppState.current
    val vm: TagEditViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val picture by vm.picture.collectAsStateWithLifecycle()
    val batch = songs.size > 1
    // The ViewModel is scoped to the activity, so it outlives this screen: clear it on the way
    // out or the next editor would open with this one's result.
    DisposableEffect(songs) { onDispose { vm.reset() } }

    val initial = remember(songs) { commonTagValues(songs) }
    val values =
        remember(songs) {
            mutableStateMapOf<TagField, String>().apply {
                initial.forEach { (field, value) -> put(field, value ?: "") }
            }
        }
    val fields = TagField.entries.filter { !batch || !it.perTrack }
    val changes = tagChanges(initial, values).filterKeys { key -> fields.any { it.key == key } }
    val changeCount = changes.size + if (picture != null) 1 else 0

    val consentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            vm.consentResult(it.resultCode == Activity.RESULT_OK)
        }
    val coverPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            if (uri != null) vm.pickCover(uri)
        }

    LaunchedEffect(state) {
        when (val s = state) {
            is EditState.Consent ->
                consentLauncher.launch(IntentSenderRequest.Builder(s.sender).build())
            EditState.Done -> {
                app.showToast(
                    if (batch) context.plural(R.plurals.ak_a_tracks_updated, songs.size)
                    else context.getString(R.string.ak_a_tags_saved),
                )
                vm.reset()
                if (batch) app.exitBatch()
                onClose()
            }
            else -> {}
        }
    }

    val saving = state is EditState.Saving
    Column(
        Modifier.fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 140.dp),
    ) {
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Back, onClick = onClose, size = 36, iconSize = 20, tint = Z.secondary)
            ConsoleLabel(
                stringResource(
                    R.string.ak_a_edit_header,
                    songs.map { it.format.shortName() }.distinct().joinToString(" "),
                ),
                Modifier.padding(start = 4.dp),
            )
        }
        Text(
            "tags",
            fontFamily = Inter,
            fontWeight = FontWeight.ExtraLight,
            fontSize = 53.sp,
            letterSpacing = (-2).sp,
            color = Z.fg,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            if (batch) context.plural(R.plurals.ak_a_batch_subtitle, songs.size)
            else songs.first().path.resolve(context),
            style = mono(11, Z.faint),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, bottom = 18.dp),
        )

        fields.forEach { field ->
            TagInput(
                field = field,
                value = values[field] ?: "",
                mixed = initial[field] == null,
                changed = isTagChanged(field, initial, values),
                enabled = !saving,
                onChange = { values[field] = it },
            )
        }
        Text(
            stringResource(if (batch) R.string.ak_a_edit_hint_batch else R.string.ak_a_edit_hint),
            style = mono(10, Z.faint),
            modifier = Modifier.padding(top = 2.dp),
        )

        CoverChoice(
            picture = picture,
            enabled = !saving,
            onKeep = vm::keepCover,
            onPick = {
                coverPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onRemove = vm::removeCover,
        )

        (state as? EditState.Error)?.let {
            Text(
                stringResource(R.string.ak_a_error, it.message),
                style = mono(12, Z.warn),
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
                style = mono(12, Z.secondary),
                modifier = Modifier.clickable(onClick = onClose).padding(12.dp),
            )
            val canSave = changeCount > 0 && !saving
            Text(
                when {
                    saving -> stringResource(R.string.ak_a_saving)
                    changeCount == 0 -> stringResource(R.string.ak_a_nothing_changed)
                    batch -> stringResource(R.string.ak_a_write_to_files, changeCount, songs.size)
                    else -> stringResource(R.string.ak_a_write_to_file, changeCount)
                },
                style = mono(12, Z.onAccent, FontWeight.Medium),
                modifier =
                    Modifier.background(
                            if (canSave) Z.accent else Z.borderStrong,
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { if (canSave) vm.save(songs, changes) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

/** Keep each file's embedded cover, put a new image in all of them, or remove it. */
@Composable
private fun CoverChoice(
    picture: TagEditor.Picture?,
    enabled: Boolean,
    onKeep: () -> Unit,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(Modifier.padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.ak_a_field_cover).uppercase(),
                style = mono(10, Z.muted).copy(letterSpacing = 1.sp),
            )
            if (picture != null) {
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.ak_a_changed), style = mono(10, Z.accentText))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.ak_a_cover_keep), picture == null) {
                if (enabled) onKeep()
            }
            Chip(
                stringResource(
                    if (picture is TagEditor.Picture.Set) R.string.ak_a_cover_chosen
                    else R.string.ak_a_cover_pick,
                ),
                picture is TagEditor.Picture.Set,
            ) {
                if (enabled) onPick()
            }
            Chip(stringResource(R.string.ak_a_cover_remove), picture == TagEditor.Picture.Remove) {
                if (enabled) onRemove()
            }
        }
    }
}

@Composable
private fun TagInput(
    field: TagField,
    value: String,
    mixed: Boolean,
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
                style = mono(10, Z.muted).copy(letterSpacing = 1.sp),
            )
            if (changed) {
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.ak_a_changed), style = mono(10, Z.accentText))
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth()
                .background(Z.field, shape)
                .border(
                    1.dp,
                    when {
                        focused -> Z.muted
                        changed -> Z.accent.copy(alpha = 0.5f)
                        else -> Z.border
                    },
                    shape,
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            if (mixed && value.isEmpty()) {
                Text(stringResource(R.string.ak_a_mixed), style = sans(15, Z.faint))
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                enabled = enabled,
                singleLine = true,
                textStyle = sans(15, Z.fg),
                cursorBrush = SolidColor(Z.accentText),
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
