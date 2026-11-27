/*
 * Copyright (c) 2026 wdlctrl
 * SettingsScreen.kt is part of akoue, a fork of Auxio.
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

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Inter
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.auxio.music.MusicSettings
import org.oxycblt.auxio.music.locations.LocationMode
import org.oxycblt.musikr.fs.Location

data class SourceState(
    val mode: LocationMode,
    val folders: List<Location.Opened>,
    val withHidden: Boolean,
    /** True once some music source is usable: folders picked, or audio permission granted. */
    val configured: Boolean,
)

/** Thin wrapper around [MusicSettings]: every change is saved immediately and triggers a rescan. */
@HiltViewModel
class SourceViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val musicSettings: MusicSettings,
) : ViewModel() {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SourceState> = _state

    private fun read(): SourceState {
        val q = musicSettings.safQuery
        val configured =
            when (musicSettings.locationMode) {
                LocationMode.SAF -> q.source.isNotEmpty()
                LocationMode.MEDIA_STORE -> hasAudioPermission(context)
            }
        return SourceState(musicSettings.locationMode, q.source, q.withHidden, configured)
    }

    fun setMode(mode: LocationMode) {
        if (musicSettings.locationMode == mode) return
        musicSettings.locationMode = mode
        _state.value = read()
    }

    /** Returns an error message, or null on success. */
    fun addFolder(uri: Uri): String? {
        val unopened = Location.Unopened.from(context, uri)
        val opened =
            unopened.open(context) ?: return context.getString(R.string.ak_d_folder_unreachable)
        val q = musicSettings.safQuery
        if (q.source.any { it.uri == opened.uri })
            return context.getString(R.string.ak_d_folder_already_added)
        musicSettings.safQuery = q.copy(source = q.source + opened)
        if (musicSettings.locationMode != LocationMode.SAF)
            musicSettings.locationMode = LocationMode.SAF
        _state.value = read()
        return null
    }

    fun removeFolder(location: Location.Opened) {
        val q = musicSettings.safQuery
        musicSettings.safQuery = q.copy(source = q.source.filterNot { it.uri == location.uri })
        _state.value = read()
    }

    fun setWithHidden(value: Boolean) {
        musicSettings.safQuery = musicSettings.safQuery.copy(withHidden = value)
        _state.value = read()
    }

    /** Re-dispatch a location change so a fresh permission grant is picked up. */
    fun permissionGranted() {
        musicSettings.forceLocationUpdate()
        _state.value = read()
    }

    companion object {
        val audioPermission =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

        fun hasAudioPermission(context: Context) =
            ContextCompat.checkSelfPermission(context, audioPermission) ==
                PackageManager.PERMISSION_GRANTED
    }
}

/**
 * Music source configuration. Shown as a full screen from the settings icon and as the first run
 * screen when nothing is configured yet.
 */
@Composable
fun SourceScreen(
    state: SourceState,
    indexingLabel: String?,
    firstRun: Boolean,
    onMode: (LocationMode) -> Unit,
    onAddFolder: (Uri) -> Unit,
    onRemove: (Location.Opened) -> Unit,
    onHidden: (Boolean) -> Unit,
    onPermissionGranted: () -> Unit,
    onRescan: () -> Unit,
    onBack: (() -> Unit)?,
    onRefresh: (() -> Unit)? = null,
    prefs: (@Composable () -> Unit)? = null,
    hidden: List<HiddenSongs.Entry> = emptyList(),
    onRestoreHidden: (HiddenSongs.Entry) -> Unit = {},
    onRestoreAllHidden: () -> Unit = {},
) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(SourceViewModel.hasAudioPermission(context)) }
    val pickFolder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) onAddFolder(uri)
        }
    val askPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasPermission = granted
            if (granted) onPermissionGranted()
        }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 140.dp),
    ) {
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconBtn(Icons.Back, onClick = onBack, size = 36, iconSize = 20)
            ConsoleLabel(
                if (firstRun) stringResource(R.string.ak_d_crumb_first_run)
                else stringResource(R.string.ak_d_crumb_config),
                Modifier.padding(start = 4.dp),
            )
        }
        Text(
            if (firstRun) stringResource(R.string.ak_d_welcome)
            else stringResource(R.string.ak_d_settings),
            fontFamily = Inter,
            fontWeight = FontWeight.ExtraLight,
            fontSize = 53.sp,
            letterSpacing = (-2).sp,
            color = Z.White,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            stringResource(R.string.ak_d_source_hint),
            style = sans(14, Z.Zinc400, FontWeight.Light),
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.ak_d_source_folders), state.mode == LocationMode.SAF) {
                onMode(LocationMode.SAF)
            }
            Chip(stringResource(R.string.ak_d_source_all), state.mode == LocationMode.MEDIA_STORE) {
                onMode(LocationMode.MEDIA_STORE)
            }
        }

        Spacer(Modifier.height(18.dp))

        when (state.mode) {
            LocationMode.SAF -> {
                ConsoleLabel(
                    stringResource(R.string.ak_d_indexed_folders, formatCount(state.folders.size)),
                )
                Spacer(Modifier.height(8.dp))
                state.folders.forEach { loc ->
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .background(Z.Surface1, shape)
                            .border(1.dp, Z.Zinc900, shape)
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            loc.path.resolve(context),
                            style = mono(12, Z.Zinc200),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconBtn(
                            Icons.Close,
                            onClick = { onRemove(loc) },
                            size = 36,
                            iconSize = 14,
                            tint = Z.Zinc500,
                        )
                    }
                }
                PrimaryButton(stringResource(R.string.ak_d_add_folder)) { pickFolder.launch(null) }
                Spacer(Modifier.height(14.dp))
                ToggleLine(stringResource(R.string.ak_d_include_hidden), state.withHidden, onHidden)
            }
            LocationMode.MEDIA_STORE -> {
                if (hasPermission) {
                    ConsoleLabel(stringResource(R.string.ak_d_perm_granted), color = Z.AccentLight)
                } else {
                    ConsoleLabel(stringResource(R.string.ak_d_perm_pending), color = Z.Amber)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(stringResource(R.string.ak_d_grant_access)) {
                        askPermission.launch(SourceViewModel.audioPermission)
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        ConsoleLabel(stringResource(R.string.ak_d_index))
        Spacer(Modifier.height(8.dp))
        Text(
            indexingLabel ?: stringResource(R.string.ak_d_ready),
            style = mono(12, if (indexingLabel == null) Z.Zinc300 else Z.Amber),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onRefresh != null)
                ConsoleButton(stringResource(R.string.ak_d_refresh), onClick = onRefresh)
            ConsoleButton(stringResource(R.string.ak_d_rescan), onClick = onRescan)
        }
        if (onRefresh != null) {
            Text(
                stringResource(R.string.ak_d_refresh_hint),
                style = sans(12, Z.Zinc500, FontWeight.Light),
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        prefs?.invoke()

        if (hidden.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ConsoleLabel(
                    stringResource(R.string.ak_d_hidden, formatCount(hidden.size)),
                    Modifier.weight(1f),
                )
                ConsoleButton(
                    stringResource(R.string.ak_d_restore_all),
                    onClick = onRestoreAllHidden,
                )
            }
            Spacer(Modifier.height(8.dp))
            hidden.forEach { entry ->
                val shape = RoundedCornerShape(12.dp)
                Row(
                    Modifier.fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .background(Z.Surface1, shape)
                        .border(1.dp, Z.Zinc900, shape)
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            entry.title,
                            style = sans(14, Z.Zinc200),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOf(entry.artist, entry.path)
                                .filter { it.isNotBlank() }
                                .joinToString(" • "),
                            style = mono(10, Z.Zinc600),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    ConsoleButton(
                        stringResource(R.string.ak_d_restore),
                        onClick = { onRestoreHidden(entry) },
                    )
                }
            }
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = mono(13, Z.Bg, FontWeight.Medium),
        modifier =
            Modifier.background(Z.Accent, RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 11.dp),
    )
}
