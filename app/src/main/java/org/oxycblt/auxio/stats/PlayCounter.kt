/*
 * Copyright (c) 2026 wdlctrl
 * PlayCounter.kt is part of akoue, a fork of Auxio.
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

/**
 * The counting rule behind [PlayTracker], with no Android in it: adds up the time a song was really
 * heard and calls [onPlayed] once per listen, when it reaches half the song or 4 minutes.
 *
 * Positions come in as functions because a playing position moves on its own between events.
 *
 * @param realtime A clock in milliseconds that only moves forward.
 */
internal class PlayCounter(private val realtime: () -> Long, private val onPlayed: () -> Unit) {
    private var durationMs: Long? = null
    private var listenedMs = 0L
    private var counted = false

    /** Position of the current song. Time only counts as heard while [isPlaying]. */
    private var position: (() -> Long)? = null
    private var isPlaying = false
    private var segmentStartPos = 0L
    private var segmentStartRealtime = 0L

    /** Start over with another song. Call [settle] first, while the old song is still current. */
    fun start(durationMs: Long?, isPlaying: Boolean, position: () -> Long) {
        this.durationMs = durationMs
        listenedMs = 0
        counted = false
        open(isPlaying, position)
    }

    /** The current song was played, paused, or moved to another position. */
    fun update(isPlaying: Boolean, position: () -> Long) {
        val before = this.position?.invoke()
        val now = position()
        // Close the old segment first so its time goes to the listen it belongs to.
        settle()
        // Same song restarted from the top (repeat one, or "previous" on the same song): a new
        // listen begins once the previous one was already counted.
        if (
            counted && before != null && now < RESTART_WINDOW_MS && before > now + RESTART_WINDOW_MS
        ) {
            listenedMs = 0
            counted = false
        }
        open(isPlaying, position)
    }

    /** Playback ended: keep what was heard and stop listening. */
    fun stop() {
        settle()
        isPlaying = false
        position = null
    }

    /** Add the time heard since the last call, counting the play if it was enough. */
    fun settle() {
        if (!isPlaying) return
        val pos = position?.invoke() ?: return
        val now = realtime()
        // Never trust more than the wall clock time that passed (guards odd position jumps).
        listenedMs += (pos - segmentStartPos).coerceIn(0, now - segmentStartRealtime + SLACK_MS)
        segmentStartPos = pos
        segmentStartRealtime = now
        val needed = threshold() ?: return
        if (!counted && listenedMs >= needed) {
            counted = true
            onPlayed()
        }
    }

    /** How much longer the song has to be heard to count, or null if there is nothing to wait. */
    fun remainingMs(): Long? {
        if (counted || !isPlaying) return null
        val pos = position?.invoke() ?: return null
        val needed = threshold() ?: return null
        return (needed - listenedMs - (pos - segmentStartPos).coerceAtLeast(0)).coerceAtLeast(0)
    }

    private fun open(isPlaying: Boolean, position: () -> Long) {
        this.isPlaying = isPlaying
        this.position = position
        segmentStartPos = position()
        segmentStartRealtime = realtime()
    }

    private fun threshold(): Long? =
        durationMs?.takeIf { it >= MIN_DURATION_MS }?.let { minOf(it / 2, MAX_THRESHOLD_MS) }

    private companion object {
        const val MIN_DURATION_MS = 30_000L
        const val MAX_THRESHOLD_MS = 4 * 60_000L
        const val RESTART_WINDOW_MS = 3_000L
        const val SLACK_MS = 2_000L
    }
}
