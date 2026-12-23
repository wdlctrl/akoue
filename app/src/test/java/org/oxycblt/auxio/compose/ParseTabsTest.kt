/*
 * Copyright (c) 2026 wdlctrl
 * ParseTabsTest.kt is part of akoue, a fork of Auxio.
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

import org.junit.Assert.assertEquals
import org.junit.Test

class ParseTabsTest {
    private val default = HomeTab.entries.map { TabEntry(it, true) }

    @Test
    fun nothingSaved_showsEverything() {
        assertEquals(default, parseTabs(null))
        assertEquals(default, parseTabs(""))
    }

    @Test
    fun keepsOrderAndVisibility() {
        val saved = HomeTab.entries.reversed().mapIndexed { i, tab -> TabEntry(tab, i % 2 == 0) }
        val raw = saved.joinToString(",") { "${it.tab.name}:${if (it.visible) 1 else 0}" }
        assertEquals(saved, parseTabs(raw))
    }

    @Test
    fun missingTabs_goToTheEnd_visible() {
        val tabs = parseTabs("FOLDERS:1,TRACKS:0")
        assertEquals(TabEntry(HomeTab.FOLDERS, true), tabs[0])
        assertEquals(TabEntry(HomeTab.TRACKS, false), tabs[1])
        assertEquals(
            listOf(HomeTab.ALBUMS, HomeTab.ARTISTS, HomeTab.GENRES, HomeTab.PLAYLISTS),
            tabs.drop(2).map { it.tab },
        )
        assertEquals(true, tabs.drop(2).all { it.visible })
    }

    @Test
    fun brokenUnknownAndRepeatedParts_areSkipped() {
        val tabs = parseTabs("ALBUMS:0,,NOPE:1,GENRES,TRACKS:1:1,ALBUMS:1")
        assertEquals(TabEntry(HomeTab.ALBUMS, false), tabs.first())
        assertEquals(HomeTab.entries.toSet(), tabs.map { it.tab }.toSet())
        assertEquals(HomeTab.entries.size, tabs.size)
    }

    @Test
    fun allHidden_showsEverything() {
        assertEquals(default, parseTabs(HomeTab.entries.joinToString(",") { "${it.name}:0" }))
    }
}
