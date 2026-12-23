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
    private val counter =
        PlayCounter(SystemClock::elapsedRealtime) { song?.let(playStats::recordPlay) }

    fun attach() {
        playbackManager.addListener(this)
        sync()
    }

    fun release() {
        playbackManager.removeListener(this)
        counter.settle()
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
        sync()
        counter.update(progression.isPlaying, progression::calculateElapsedPositionMs)
        scheduleCheck()
    }

    override fun onSessionEnded() {
        counter.stop()
        checkJob?.cancel()
    }

    /** React to the current song changing. */
    private fun sync() {
        val current = playbackManager.currentSong
        if (current == song) return
        // While [song] is still the old one, so a play counted here goes to it.
        counter.settle()
        song = current
        val progression = playbackManager.progression
        counter.start(
            current?.durationMs,
            progression.isPlaying,
            progression::calculateElapsedPositionMs,
        )
        scheduleCheck()
    }

    /** While playing, wake up exactly when the threshold should be reached. */
    private fun scheduleCheck() {
        checkJob?.cancel()
        val remaining = counter.remainingMs() ?: return
        checkJob = scope.launch {
            delay(remaining + 250)
            counter.settle()
            scheduleCheck()
        }
    }
}
