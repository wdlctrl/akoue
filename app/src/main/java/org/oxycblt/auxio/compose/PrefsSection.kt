/*
 * Copyright (c) 2026 wdlctrl
 * PrefsSection.kt is part of akoue, a fork of Auxio.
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.preference.PreferenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.theme.Z
import org.oxycblt.auxio.compose.theme.mono
import org.oxycblt.auxio.compose.theme.sans
import org.oxycblt.auxio.image.CoverMode

data class LibraryPrefsState(val intelligentSorting: Boolean, val coverMode: CoverMode)

/**
 * Writes the Auxio backend preferences that Akoue exposes. The backend listens to these keys:
 * changing the sorting triggers a reindex by itself; cover mode needs an explicit rescan.
 */
@HiltViewModel
class LibraryPrefsViewModel @Inject constructor(@ApplicationContext private val context: Context) :
    ViewModel() {
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    private val sortKey = context.getString(R.string.set_key_auto_sort_names)
    private val coverKey = context.getString(R.string.set_key_cover_mode)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<LibraryPrefsState> = _state

    private fun read() =
        LibraryPrefsState(
            intelligentSorting = prefs.getBoolean(sortKey, true),
            coverMode = CoverMode.fromIntCode(prefs.getInt(coverKey, Int.MIN_VALUE)) ?: CoverMode.BALANCED,
        )

    fun setIntelligentSorting(value: Boolean) {
        prefs.edit { putBoolean(sortKey, value) }
        _state.value = read()
    }

    /** Returns true if the value changed (and so the covers must be rebuilt). */
    fun setCoverMode(value: CoverMode): Boolean {
        if (_state.value.coverMode == value) return false
        prefs.edit { putInt(coverKey, value.intCode) }
        _state.value = read()
        return true
    }
}

private val CoverMode.label: String
    get() =
        when (this) {
            CoverMode.OFF -> "desligado"
            CoverMode.SAVE_SPACE -> "economia"
            CoverMode.BALANCED -> "equilibrado"
            CoverMode.HIGH_QUALITY -> "alta qualidade"
            CoverMode.AS_IS -> "original"
        }

private val CoverMode.hint: String
    get() =
        when (this) {
            CoverMode.OFF -> "não carrega capas."
            CoverMode.SAVE_SPACE -> "capas pequenas (500px), ocupam pouco espaço."
            CoverMode.BALANCED -> "750px, bom meio-termo."
            CoverMode.HIGH_QUALITY -> "1000px em qualidade máxima."
            CoverMode.AS_IS -> "a imagem do arquivo, sem conversão. Pode ocupar bastante espaço."
        }

/** Appearance + library preferences, shown below the source settings. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PrefsSection(state: LibraryPrefsState, onSorting: (Boolean) -> Unit, onCoverMode: (CoverMode) -> Unit) {
    Column {
        // --- Appearance ---
        Spacer(Modifier.height(28.dp))
        ConsoleLabel("APARÊNCIA")
        Spacer(Modifier.height(12.dp))
        Text("cor de destaque", style = sans(14, Z.Zinc200))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Accent.entries.forEach { accent ->
                val selected = UiPrefs.accent == accent
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(36.dp)
                            .clip(CircleShape)
                            .border(2.dp, if (selected) Z.White else Z.Zinc800, CircleShape)
                            .padding(5.dp)
                            .background(accent.main, CircleShape)
                            .combinedClickableCompat { UiPrefs.chooseAccent(accent) },
                    )
                    Text(
                        accent.label,
                        style = mono(9, if (selected) Z.Zinc200 else Z.Zinc600),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text("formato da capa", style = sans(14, Z.Zinc200))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CoverShape.entries.forEach { shape ->
                Chip(shape.label, UiPrefs.coverShape == shape) { UiPrefs.chooseCoverShape(shape) }
            }
        }

        // --- Library tabs ---
        Spacer(Modifier.height(28.dp))
        ConsoleLabel("ABAS DA BIBLIOTECA")
        Text(
            "marque as abas que aparecem na tela inicial e use as setas para mudar a ordem.",
            style = sans(12, Z.Zinc500, FontWeight.Light),
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
        )
        val tabs = UiPrefs.tabs
        tabs.forEachIndexed { i, entry ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    ToggleLine(entry.tab.title, entry.visible) { UiPrefs.setTabVisible(entry.tab, it) }
                }
                ConsoleButton(
                    "↑",
                    onClick = { UiPrefs.moveTab(entry.tab, -1) },
                    modifier = Modifier.padding(end = 6.dp),
                    active = false,
                    enabled = i > 0,
                )
                ConsoleButton("↓", onClick = { UiPrefs.moveTab(entry.tab, +1) }, enabled = i < tabs.lastIndex)
            }
        }

        // --- Music ---
        Spacer(Modifier.height(28.dp))
        ConsoleLabel("MÚSICA")
        Spacer(Modifier.height(4.dp))
        ToggleLine("ordenação inteligente", state.intelligentSorting, onSorting)
        Text(
            "ignora artigos (\"the\", \"a\", \"o\") e ordena números pelo valor. Reindexa a biblioteca.",
            style = sans(12, Z.Zinc500, FontWeight.Light),
            modifier = Modifier.padding(start = 32.dp),
        )

        Spacer(Modifier.height(18.dp))
        Text("qualidade das capas", style = sans(14, Z.Zinc200))
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CoverMode.entries.forEach { mode -> Chip(mode.label, state.coverMode == mode) { onCoverMode(mode) } }
        }
        Text(
            state.coverMode.hint + " Mudar reescaneia a biblioteca.",
            style = sans(12, Z.Zinc500, FontWeight.Light),
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Text(
        text,
        style = mono(12, if (selected) Z.Bg else Z.Zinc300, FontWeight.Medium),
        modifier =
            Modifier.clip(shape)
                .background(if (selected) Z.White else Z.Zinc900, shape)
                .border(1.dp, if (selected) Z.White else Z.Zinc800, shape)
                .combinedClickableCompat(onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}
