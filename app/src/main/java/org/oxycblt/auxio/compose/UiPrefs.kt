/*
 * Copyright (c) 2026 wdlctrl
 * UiPrefs.kt is part of akoue, a fork of Auxio.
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
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.oxycblt.auxio.R
import org.oxycblt.auxio.widgets.WidgetProvider

/**
 * Accent colors as main / dark (pressed) / light (active text and icons on black) / ink (active
 * text and icons on the light theme, at least 4.5:1). ORANGE is the brand color and the default.
 */
enum class Accent(
    @StringRes val label: Int,
    val main: Color,
    val dark: Color,
    val light: Color,
    val ink: Color,
) {
    ORANGE(
        R.string.ak_accent_orange,
        Color(0xFFFF5500),
        Color(0xFFCC4400),
        Color(0xFFFF7733),
        Color(0xFFCC4400),
    ),
    EMERALD(
        R.string.ak_accent_emerald,
        Color(0xFF10B981),
        Color(0xFF059669),
        Color(0xFF34D399),
        Color(0xFF047857),
    ),
    CYAN(
        R.string.ak_accent_cyan,
        Color(0xFF06B6D4),
        Color(0xFF0891B2),
        Color(0xFF22D3EE),
        Color(0xFF0E7490),
    ),
    VIOLET(
        R.string.ak_accent_violet,
        Color(0xFF8B5CF6),
        Color(0xFF7C3AED),
        Color(0xFFA78BFA),
        Color(0xFF7C3AED),
    ),
    PINK(
        R.string.ak_accent_pink,
        Color(0xFFEC4899),
        Color(0xFFDB2777),
        Color(0xFFF472B6),
        Color(0xFFBE185D),
    ),
}

/** Light or dark interface. DARK is the default, so nothing changes for whoever already uses it. */
enum class ThemeMode(@StringRes val label: Int) {
    DARK(R.string.ak_theme_dark),
    LIGHT(R.string.ak_theme_light),
    SYSTEM(R.string.ak_theme_system);

    fun isLight(systemDark: Boolean) =
        when (this) {
            DARK -> false
            LIGHT -> true
            SYSTEM -> !systemDark
        }

    /** For code outside Compose (the widget): reads night mode from [context]. */
    fun isLight(context: Context) =
        isLight(
            context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES,
        )
}

enum class CoverShape(@StringRes val label: Int) {
    SQUARE(R.string.ak_shape_square),
    ROUND(R.string.ak_shape_round),
}

/** Order of the tracks tab. The button in the sub-bar cycles through these. */
enum class SongSort(@StringRes val label: Int) {
    TITLE(R.string.ak_c_sort_title),
    ARTIST(R.string.ak_c_sort_artist),
    GENRE(R.string.ak_c_sort_genre),
    PLAYS(R.string.ak_c_sort_by_plays);

    val next: SongSort
        get() = entries[(ordinal + 1) % entries.size]
}

/** A home tab and whether it is shown. */
data class TabEntry(val tab: HomeTab, val visible: Boolean)

/**
 * Akoue-only interface preferences. Backed by SharedPreferences but exposed as Compose state, so
 * every screen updates the moment a value changes.
 */
object UiPrefs {
    private const val KEY_ACCENT = "akoue_accent"
    private const val KEY_THEME = "akoue_theme"
    private const val KEY_SHELF_DARK = "akoue_shelf_always_dark"
    private const val KEY_COVER_SHAPE = "akoue_cover_shape"
    private const val KEY_TABS = "akoue_home_tabs"
    private const val KEY_SONG_SORT = "akoue_song_sort"
    private const val KEY_QUICK_PLAYLIST = "akoue_quick_playlist"
    private const val KEY_QUICK_PLAYLIST_PENDING = "akoue_quick_playlist_pending"
    private const val KEY_QUICK_PLAYLIST_PREEXISTING = "akoue_quick_playlist_preexisting"

    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null

    var accent by mutableStateOf(Accent.ORANGE)
        private set

    var theme by mutableStateOf(ThemeMode.DARK)
        private set

    /** Shelf mode stays dark even on the light theme (night use, OLED). On by default. */
    var shelfAlwaysDark by mutableStateOf(true)
        private set

    var coverShape by mutableStateOf(CoverShape.SQUARE)
        private set

    var songSort by mutableStateOf(SongSort.TITLE)
        private set

    /** UID of the playlist the cover double tap adds to: the last one songs were added to. */
    var quickPlaylist by mutableStateOf<String?>(null)
        private set

    /** Name of a playlist just created, until it shows up in the library and gets its UID. */
    var quickPlaylistPending by mutableStateOf<String?>(null)
        private set

    /** UIDs of playlists that already had [quickPlaylistPending]'s name: never the new one. */
    var quickPlaylistPreexisting: Set<String> = emptySet()
        private set

    /** Every tab, in display order, including hidden ones. */
    var tabs by mutableStateOf(HomeTab.entries.map { TabEntry(it, true) })
        private set

    val visibleTabs: List<HomeTab>
        get() = tabs.filter { it.visible }.map { it.tab }

    fun init(context: Context) {
        if (prefs != null) return
        val p = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        prefs = p
        appContext = context.applicationContext
        theme =
            p.getString(KEY_THEME, null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK
        shelfAlwaysDark = p.getBoolean(KEY_SHELF_DARK, true)
        accent =
            p.getString(KEY_ACCENT, null)?.let { runCatching { Accent.valueOf(it) }.getOrNull() }
                ?: Accent.ORANGE
        coverShape =
            p.getString(KEY_COVER_SHAPE, null)?.let {
                runCatching { CoverShape.valueOf(it) }.getOrNull()
            } ?: CoverShape.SQUARE
        tabs = parseTabs(p.getString(KEY_TABS, null))
        songSort =
            p.getString(KEY_SONG_SORT, null)?.let {
                runCatching { SongSort.valueOf(it) }.getOrNull()
            } ?: SongSort.TITLE
        quickPlaylist = p.getString(KEY_QUICK_PLAYLIST, null)
        quickPlaylistPending = p.getString(KEY_QUICK_PLAYLIST_PENDING, null)
        quickPlaylistPreexisting =
            p.getStringSet(KEY_QUICK_PLAYLIST_PREEXISTING, null)?.toSet() ?: emptySet()
    }

    fun rememberQuickPlaylist(uid: String?) {
        quickPlaylist = uid
        quickPlaylistPending = null
        quickPlaylistPreexisting = emptySet()
        prefs?.edit {
            putString(KEY_QUICK_PLAYLIST, uid)
            remove(KEY_QUICK_PLAYLIST_PENDING)
            remove(KEY_QUICK_PLAYLIST_PREEXISTING)
        }
    }

    /**
     * A playlist named [name] is being created; it becomes the quick playlist once it exists.
     * [preexisting] are the UIDs of playlists that already have that name, so they aren't taken for
     * the new one.
     */
    fun rememberCreatedPlaylist(name: String, preexisting: Set<String>) {
        quickPlaylistPending = name
        quickPlaylistPreexisting = preexisting
        prefs?.edit {
            putString(KEY_QUICK_PLAYLIST_PENDING, name)
            putStringSet(KEY_QUICK_PLAYLIST_PREEXISTING, preexisting)
        }
    }

    fun chooseAccent(value: Accent) {
        accent = value
        prefs?.edit { putString(KEY_ACCENT, value.name) }
        refreshWidget()
    }

    fun chooseTheme(value: ThemeMode) {
        theme = value
        prefs?.edit { putString(KEY_THEME, value.name) }
        refreshWidget()
    }

    fun chooseShelfAlwaysDark(value: Boolean) {
        shelfAlwaysDark = value
        prefs?.edit { putBoolean(KEY_SHELF_DARK, value) }
    }

    /** The widget is drawn by the service: ask it to redraw with the new colors. */
    fun refreshWidget() {
        val context = appContext ?: return
        context.sendBroadcast(
            Intent(WidgetProvider.ACTION_WIDGET_UPDATE)
                .setPackage(context.packageName)
                .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY),
        )
    }

    fun chooseCoverShape(value: CoverShape) {
        coverShape = value
        prefs?.edit { putString(KEY_COVER_SHAPE, value.name) }
    }

    fun chooseSongSort(value: SongSort) {
        songSort = value
        prefs?.edit { putString(KEY_SONG_SORT, value.name) }
    }

    /** Show or hide [tab]. The last visible tab can't be hidden. */
    fun setTabVisible(tab: HomeTab, visible: Boolean) {
        if (!visible && visibleTabs.size <= 1) return
        saveTabs(tabs.map { if (it.tab == tab) it.copy(visible = visible) else it })
    }

    /** Move [tab] one position up (-1) or down (+1). */
    fun moveTab(tab: HomeTab, delta: Int) {
        val list = tabs.toMutableList()
        val i = list.indexOfFirst { it.tab == tab }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        list.add(j, list.removeAt(i))
        saveTabs(list)
    }

    private fun saveTabs(list: List<TabEntry>) {
        tabs = list
        prefs?.edit {
            putString(
                KEY_TABS,
                list.joinToString(",") { "${it.tab.name}:${if (it.visible) 1 else 0}" },
            )
        }
    }

    /** Stored as "TRACKS:1,ALBUMS:0,...". Unknown entries are dropped, new tabs are appended. */
    private fun parseTabs(raw: String?): List<TabEntry> {
        val parsed =
            raw.orEmpty()
                .split(',')
                .mapNotNull { part ->
                    val (name, flag) =
                        part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                    val tab =
                        runCatching { HomeTab.valueOf(name) }.getOrNull() ?: return@mapNotNull null
                    TabEntry(tab, flag == "1")
                }
                .distinctBy { it.tab }
        val missing =
            HomeTab.entries.filter { t -> parsed.none { it.tab == t } }.map { TabEntry(it, true) }
        val all = parsed + missing
        return if (all.none { it.visible }) all.map { it.copy(visible = true) } else all
    }
}
