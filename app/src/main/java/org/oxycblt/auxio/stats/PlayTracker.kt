/*
 * Copyright (c) 2026 wdlctrl
 * PlayTracker.kt is part of akoue, a fork of Auxio.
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

import android.os.SystemClock
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.oxycblt.auxio.playback.state.PlaybackStateManager
import org.oxycblt.auxio.playback.state.Progression
import org.oxycblt.auxio.playback.state.QueueChange
import org.oxycblt.musikr.MusicParent
import org.oxycblt.musikr.Song

/**
 * Decides when a song counts as "played": after it was actually heard for half its length or 4
 * minutes, whichever comes first (the Last.fm rule). Songs under 30 seconds never count. Skipping
 * or seeking doesn't count as listening time.
 *
 * Lives in the playback service, so it works with the UI closed.
 */
class PlayTracker
@Inject
constructor(private val playbackManager: PlaybackStateManager, private val playStats: PlayStats) :
    PlaybackStateManager.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var checkJob: Job? = null

    private var song: Song? = null
    private var listenedMs = 0L
    private var counted = false

    /** Open listening segment, if the player is advancing. */
    private var progression: Progression? = null
    private var segmentStartPos = 0L
    private var segmentStartRealtime = 0L

    fun attach() {
        playbackManager.addListener(this)
        sync()
    }

    fun release() {
        playbackManager.removeListener(this)
        closeSegment()
        scope.cancel()
    }

    override fun onIndexMoved(index: Int) = sync()

    override fun onQueueChanged(queue: List<Song>, index: Int, change: QueueChange) = sync()

    override fun onNewPlayback(
        parent: MusicParent?,
        queue: List<Song>,
        index: Int,
        isShuffled: Boolean,
    ) = sync()

    override fun onProgressionChanged(progression: Progression) {
        val before = this.progression?.calculateElapsedPositionMs()
        sync()
        val now = progression.calculateElapsedPositionMs()
        // Close the old segment first so its time goes to the listen it belongs to.
        closeSegment()
        // Same song restarted from the top (repeat one, or "previous" on the same song): a new
        // listen begins once the previous one was already counted.
        if (
            counted && before != null && now < RESTART_WINDOW_MS && before > now + RESTART_WINDOW_MS
        ) {
            listenedMs = 0
            counted = false
        }
        openSegment(progression)
        scheduleCheck()
    }

    override fun onSessionEnded() {
        closeSegment()
        progression = null
        checkJob?.cancel()
    }

    /** React to the current song changing. */
    private fun sync() {
        val current = playbackManager.currentSong
        if (current == song) return
        closeSegment()
        song = current
        listenedMs = 0
        counted = false
        openSegment(playbackManager.progression)
        scheduleCheck()
    }

    private fun openSegment(progression: Progression) {
        this.progression = progression.takeIf { it.isPlaying }
        segmentStartPos = progression.calculateElapsedPositionMs()
        segmentStartRealtime = SystemClock.elapsedRealtime()
    }

    private fun closeSegment() {
        val p = progression ?: return
        val heard = p.calculateElapsedPositionMs() - segmentStartPos
        val wall = SystemClock.elapsedRealtime() - segmentStartRealtime
        // Never trust more than the wall clock time that passed (guards odd position jumps).
        listenedMs += heard.coerceIn(0, wall + SLACK_MS)
        segmentStartPos = p.calculateElapsedPositionMs()
        segmentStartRealtime = SystemClock.elapsedRealtime()
        checkCount()
    }

    private fun threshold(song: Song): Long? {
        if (song.durationMs < MIN_DURATION_MS) return null
        return minOf(song.durationMs / 2, MAX_THRESHOLD_MS)
    }

    private fun checkCount() {
        val s = song ?: return
        if (counted) return
        val needed = threshold(s) ?: return
        if (listenedMs >= needed) {
            counted = true
            playStats.recordPlay(s)
        }
    }

    /** While playing, wake up exactly when the threshold should be reached. */
    private fun scheduleCheck() {
        checkJob?.cancel()
        val s = song ?: return
        if (counted || progression == null) return
        val needed = threshold(s) ?: return
        val openMs = (progression?.calculateElapsedPositionMs() ?: 0) - segmentStartPos
        val remaining = needed - listenedMs - openMs.coerceAtLeast(0)
        checkJob = scope.launch {
            delay(remaining.coerceAtLeast(0) + 250)
            closeSegment()
            if (!counted) scheduleCheck()
        }
    }

    private companion object {
        const val MIN_DURATION_MS = 30_000L
        const val MAX_THRESHOLD_MS = 4 * 60_000L
        const val RESTART_WINDOW_MS = 3_000L
        const val SLACK_MS = 2_000L
    }
}
