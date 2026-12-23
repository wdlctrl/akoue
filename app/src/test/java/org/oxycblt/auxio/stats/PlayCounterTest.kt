/*
 * Copyright (c) 2026 wdlctrl
 * PlayCounterTest.kt is part of akoue, a fork of Auxio.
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
package org.oxycblt.auxio.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayCounterTest {
    private var clock = 1_000_000L
    private var plays = 0
    private val counter = PlayCounter({ clock }) { plays++ }

    /** A position that moves with the clock while [playing], like the real player's. */
    private fun at(positionMs: Long, playing: Boolean = true): () -> Long {
        val created = clock
        return { if (playing) positionMs + clock - created else positionMs }
    }

    private fun start(durationMs: Long) = counter.start(durationMs, true, at(0))

    private fun play(positionMs: Long) = counter.update(true, at(positionMs))

    private fun pause(positionMs: Long) = counter.update(false, at(positionMs, false))

    private fun hear(ms: Long) {
        clock += ms
        counter.settle()
    }

    @Test
    fun countsAtHalfTheSong_onlyOnce() {
        start(200_000)
        hear(99_999)
        assertEquals(0, plays)
        hear(1)
        assertEquals(1, plays)
        hear(100_000)
        assertEquals(1, plays)
    }

    @Test
    fun longSongs_countAtFourMinutes() {
        start(3_600_000)
        hear(239_999)
        assertEquals(0, plays)
        hear(1)
        assertEquals(1, plays)
    }

    @Test
    fun songsUnder30Seconds_neverCount() {
        start(29_999)
        hear(29_999)
        assertEquals(0, plays)
        assertNull(counter.remainingMs())

        start(30_000)
        hear(15_000)
        assertEquals(1, plays)
    }

    @Test
    fun seekingForward_isNotListening() {
        start(200_000)
        hear(10_000)
        play(190_000)
        hear(10_000)
        assertEquals(0, plays)
    }

    @Test
    fun seekingBack_keepsWhatWasHeard() {
        start(200_000)
        hear(60_000)
        play(30_000)
        hear(39_999)
        assertEquals(0, plays)
        hear(1)
        assertEquals(1, plays)
    }

    @Test
    fun positionJumpWithoutAnEvent_isLimitedByTheClock() {
        var position = 0L
        counter.start(200_000, true) { position }
        clock += 1_000
        position = 150_000
        counter.settle()
        assertEquals(0, plays)
        // 1 s of clock + 2 s of slack.
        assertEquals(97_000L, counter.remainingMs())
    }

    @Test
    fun pausedTime_isNotListening() {
        start(200_000)
        hear(60_000)
        pause(60_000)
        assertNull(counter.remainingMs())
        hear(3_600_000)
        assertEquals(0, plays)
        play(60_000)
        assertEquals(40_000L, counter.remainingMs())
        hear(40_000)
        assertEquals(1, plays)
    }

    @Test
    fun buffering_isNotListening() {
        counter.start(200_000, true, at(0, playing = false))
        hear(300_000)
        assertEquals(0, plays)
        assertEquals(100_000L, counter.remainingMs())
    }

    @Test
    fun repeatOne_countsEachTime() {
        start(200_000)
        repeat(3) {
            clock += 200_000
            play(0)
        }
        assertEquals(3, plays)
    }

    @Test
    fun restartingAfterPause_countsAgain() {
        start(200_000)
        hear(150_000)
        pause(150_000)
        pause(0)
        play(0)
        hear(100_000)
        assertEquals(2, plays)
    }

    @Test
    fun seekingBackToTheMiddle_isNotARestart() {
        start(200_000)
        hear(120_000)
        play(50_000)
        hear(150_000)
        assertEquals(1, plays)
    }

    @Test
    fun restartingBeforeItCounted_addsUp() {
        start(200_000)
        hear(60_000)
        play(0)
        hear(40_000)
        assertEquals(1, plays)
    }

    @Test
    fun anotherSong_startsFromZero() {
        start(200_000)
        hear(90_000)
        start(200_000)
        hear(90_000)
        assertEquals(0, plays)
        hear(10_000)
        assertEquals(1, plays)
    }

    @Test
    fun stop_keepsWhatWasHeard_andEndsTheWait() {
        start(200_000)
        clock += 100_000
        counter.stop()
        assertEquals(1, plays)
        assertNull(counter.remainingMs())

        start(200_000)
        hear(10_000)
        counter.stop()
        hear(500_000)
        assertEquals(1, plays)
    }

    @Test
    fun noSong_countsNothing() {
        counter.start(null, true, at(0))
        hear(500_000)
        assertEquals(0, plays)
        assertNull(counter.remainingMs())
    }
}
