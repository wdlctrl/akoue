/*
 * Copyright (c) 2021 Auxio Project
 * WidgetProvider.kt is part of Auxio.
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

package org.oxycblt.auxio.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import org.oxycblt.auxio.BuildConfig
import org.oxycblt.auxio.R
import org.oxycblt.auxio.compose.UiPrefs
import org.oxycblt.auxio.compose.artistLabel
import org.oxycblt.auxio.compose.label
import org.oxycblt.auxio.compose.techShort
import org.oxycblt.auxio.music.resolve
import org.oxycblt.auxio.playback.state.RepeatMode
import org.oxycblt.auxio.ui.UISettings
import org.oxycblt.auxio.ui.UISettingsImpl
import timber.log.Timber as L

/**
 * The [AppWidgetProvider] for the "Now Playing" widget. This widget shows the current playback
 * state alongside actions to control it.
 *
 * @author Alexander Capehart (OxygenCobalt)
 */
class WidgetProvider : AppWidgetProvider() {
    /**
     * Query current hosts instead of caching presence, so adding a widget takes effect immediately.
     */
    fun hasInstances(context: Context): Boolean =
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, this::class.java))
            .isNotEmpty()

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        requestUpdate(context)
        // Revert to the default layout for now until we get a response from WidgetComponent.
        // If we don't, then we will stick with the default widget layout.
        reset(context, UISettingsImpl(context))
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        // Another adaptive layout backport for API 21+: We are unable to immediately update
        // the layout ourselves when the widget dimensions change, so we need to request
        // an update from WidgetComponent first.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            requestUpdate(context)
        }
    }

    /**
     * Update the currently shown layout based on the given [WidgetComponent.PlaybackState]
     *
     * @param context [Context] required to update the widget layout.
     * @param uiSettings [UISettings] to obtain round mode configuration
     * @param state [WidgetComponent.PlaybackState] to show, or null if no playback is going on.
     */
    fun update(context: Context, uiSettings: UISettings, state: WidgetComponent.PlaybackState?) {
        if (state == null) {
            // No state, use the default widget.
            L.d("No state provided, returning to default")
            reset(context, uiSettings)
            return
        }

        val awm = AppWidgetManager.getInstance(context)
        val pendingIntents = WidgetPendingIntents(context)

        // Create and configure each possible layout for the widget. These dimensions seem
        // arbitrary, but they are actually the minimum dimensions required to fit all of
        // the widget elements, plus some leeway for text sizing.
        UiPrefs.init(context)
        val views =
            mapOf(
                SizeF(180f, 48f) to newBarLayout(context, state, pendingIntents, wide = false),
                SizeF(304f, 48f) to newBarLayout(context, state, pendingIntents, wide = true),
                SizeF(180f, 80f) to newStripLayout(context, state, pendingIntents, wide = false),
                SizeF(304f, 80f) to newStripLayout(context, state, pendingIntents, wide = true),
                SizeF(180f, 152f) to newCardLayout(context, state, pendingIntents, wide = false),
                SizeF(304f, 152f) to newCardLayout(context, state, pendingIntents, wide = true),
                SizeF(180f, 272f) to newPosterLayout(context, state, pendingIntents, wide = false),
                SizeF(304f, 272f) to newPosterLayout(context, state, pendingIntents, wide = true),
            )

        // This is the order in which we will disable cover art layouts if they exceed the
        // maximum bitmap memory usage. (See the comment in the loop below for more info.)
        val victims =
            mutableSetOf(
                R.layout.ak_widget_strip,
                R.layout.ak_widget_card,
                R.layout.ak_widget_poster,
            )

        // Manually update AppWidgetManager with the new views.
        val component = ComponentName(context, this::class.java)
        while (victims.isNotEmpty()) {
            try {
                awm.updateAppWidgetCompat(context, component, views)
                L.d("Successfully updated RemoteViews layout")
                return
            } catch (e: IllegalArgumentException) {
                val msg = e.message ?: return
                if (
                    !msg.startsWith(
                        "RemoteViews for widget update exceeds maximum bitmap memory usage",
                    )
                ) {
                    throw e
                }
                // Some android devices on Android 12-14 suffer from a bug where the maximum bitmap
                // size calculation does not factor in bitmaps shared across multiple RemoteView
                // forms.
                // To mitigate an outright crash, progressively disable layouts that contain cover
                // art
                // in order of least to most commonly used until it actually works.
                val victim = victims.first()
                views.values
                    .filter { it.layoutId == victim }
                    .forEach { it.setImageViewBitmap(R.id.widget_cover, null) }
                victims.remove(victim)
            } catch (e: Exception) {
                // Layout update failed, gracefully degrade to the default widget.
                L.w("Unable to update widget: $e")
                reset(context, uiSettings)
            }
        }
        // We flat-out cannot fit the bitmap into the widget. Weird.
        L.w("Unable to update widget: Bitmap too large")
        reset(context, uiSettings)
    }

    /**
     * Revert to the default layout that displays "No music playing".
     *
     * @param context [Context] required to update the widget layout.
     */
    fun reset(context: Context, uiSettings: UISettings) {
        L.d("Using default layout")
        val layout = newDefaultLayout(context)
        AppWidgetManager.getInstance(context)
            .updateAppWidget(ComponentName(context, this::class.java), layout)
    }

    // --- INTERNAL METHODS ---

    /**
     * Request an update from [WidgetComponent].
     *
     * @param context [Context] required to send update request broadcast.
     */
    private fun requestUpdate(context: Context) {
        L.d("Sending update intent to PlaybackService")
        val intent = Intent(ACTION_WIDGET_UPDATE).addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
        context.sendBroadcast(intent)
    }

    // --- LAYOUTS ---
    // akoue look: black card (near-white on the light theme), Inter + JetBrains Mono, round play
    // button like the mini player, shuffle/repeat lit in the accent chosen in the app.

    private fun newDefaultLayout(context: Context): RemoteViews {
        UiPrefs.init(context)
        val views = newRemoteViews(context, R.layout.ak_widget_default)
        if (isLight(context)) {
            views.setBackgroundResource(android.R.id.background, R.drawable.ak_widget_bg_light)
            views.setTextColor(R.id.widget_logo, LIGHT_TEXT)
        }
        return views
    }

    /** Follows the app's theme setting (see ThemeMode). */
    private fun isLight(context: Context) = UiPrefs.theme.isLight(context)

    /** Accent for lit icons: the darker ink on the light card, so it reads on white. */
    private fun accentOn(context: Context) =
        (if (isLight(context)) UiPrefs.accent.ink else UiPrefs.accent.main).toArgb()

    /**
     * The layouts are drawn dark; on the light theme, swap the card, text and button colors. The
     * "now playing" label and the off icons are zinc 500, readable on both.
     */
    private fun RemoteViews.applyTheme(context: Context): RemoteViews {
        if (!isLight(context)) return this
        setBackgroundResource(android.R.id.background, R.drawable.ak_widget_bg_light)
        setTextColor(R.id.widget_song, LIGHT_TEXT)
        setTextColor(R.id.widget_artist, LIGHT_SECONDARY)
        setBackgroundResource(R.id.widget_play_pause, R.drawable.ak_widget_play_bg_light)
        setInt(R.id.widget_play_pause, "setColorFilter", LIGHT_ON_PLAY)
        setInt(R.id.widget_skip_prev, "setColorFilter", LIGHT_ICON)
        setInt(R.id.widget_skip_next, "setColorFilter", LIGHT_ICON)
        return this
    }

    /** One row: title, artist and play/next (plus prev when it's wide). */
    private fun newBarLayout(
        context: Context,
        state: WidgetComponent.PlaybackState,
        pendingIntents: WidgetPendingIntents,
        wide: Boolean,
    ) =
        newRemoteViews(context, R.layout.ak_widget_bar, pendingIntents.main)
            .applyTheme(context)
            .setupText(context, state)
            .setupTimelineControls(pendingIntents, state)
            .showIf(R.id.widget_skip_prev, wide)

    /** Small cover, text and prev/play/next in one row. Narrow: no cover and no prev. */
    private fun newStripLayout(
        context: Context,
        state: WidgetComponent.PlaybackState,
        pendingIntents: WidgetPendingIntents,
        wide: Boolean,
    ) =
        newRemoteViews(context, R.layout.ak_widget_strip, pendingIntents.main)
            .applyTheme(context)
            .setupCover(context, state.takeIf { wide })
            .setupText(context, state)
            .setupTimelineControls(pendingIntents, state)
            .showIf(R.id.widget_cover, wide)
            .showIf(R.id.widget_skip_prev, wide)

    private fun RemoteViews.showIf(id: Int, visible: Boolean): RemoteViews {
        if (!visible) setViewVisibility(id, View.GONE)
        return this
    }

    /** Cover beside the title, controls underneath. Shuffle/repeat only when it's wide. */
    private fun newCardLayout(
        context: Context,
        state: WidgetComponent.PlaybackState,
        pendingIntents: WidgetPendingIntents,
        wide: Boolean,
    ) =
        newRemoteViews(context, R.layout.ak_widget_card, pendingIntents.main)
            .applyTheme(context)
            .setupCover(context, state)
            .setupText(context, state)
            .setupDot(context)
            .setupControls(context, pendingIntents, state, wide)

    /** Big cover on top, text and controls underneath. */
    private fun newPosterLayout(
        context: Context,
        state: WidgetComponent.PlaybackState,
        pendingIntents: WidgetPendingIntents,
        wide: Boolean,
    ) =
        newRemoteViews(context, R.layout.ak_widget_poster, pendingIntents.main)
            .applyTheme(context)
            .setupCover(context, state)
            .setupText(context, state)
            .setupDot(context)
            .setupControls(context, pendingIntents, state, wide)

    private fun RemoteViews.setupCover(
        context: Context,
        state: WidgetComponent.PlaybackState?,
    ): RemoteViews {
        // Skip the bitmap when the cover is hidden, so it doesn't count against the memory limit.
        if (state == null) return this
        val cover = state.cover ?: generatedCover(context, state.song)
        setImageViewBitmap(R.id.widget_cover, cover)
        setContentDescription(
            R.id.widget_cover,
            context.getString(R.string.desc_album_cover, state.song.album.name.resolve(context)),
        )
        return this
    }

    /** Title, and "artist • FLAC • 48kHz" like the mini player. */
    private fun RemoteViews.setupText(
        context: Context,
        state: WidgetComponent.PlaybackState,
    ): RemoteViews {
        setTextViewText(R.id.widget_song, state.song.label(context))
        setTextViewText(
            R.id.widget_artist,
            listOf(state.song.artistLabel(context), state.song.techShort())
                .filter { it.isNotBlank() }
                .joinToString(" • "),
        )
        return this
    }

    private fun RemoteViews.setupDot(context: Context): RemoteViews {
        setInt(R.id.widget_dot, "setColorFilter", accentOn(context))
        return this
    }

    private fun RemoteViews.setupTimelineControls(
        pendingIntents: WidgetPendingIntents,
        state: WidgetComponent.PlaybackState,
    ): RemoteViews {
        setOnClickPendingIntent(R.id.widget_play_pause, pendingIntents.playPause)
        setImageViewResource(
            R.id.widget_play_pause,
            if (state.isPlaying) R.drawable.ak_w_pause else R.drawable.ak_w_play,
        )
        // Timeline elements should always be left-to-right.
        setLayoutDirection(R.id.widget_controls, View.LAYOUT_DIRECTION_LTR)
        setOnClickPendingIntent(R.id.widget_skip_prev, pendingIntents.skipPrevious)
        setOnClickPendingIntent(R.id.widget_skip_next, pendingIntents.skipNext)
        return this
    }

    private fun RemoteViews.setupControls(
        context: Context,
        pendingIntents: WidgetPendingIntents,
        state: WidgetComponent.PlaybackState,
        wide: Boolean,
    ): RemoteViews {
        setupTimelineControls(pendingIntents, state)
        if (!wide) {
            setViewVisibility(R.id.widget_shuffle, View.GONE)
            setViewVisibility(R.id.widget_repeat, View.GONE)
            return this
        }
        val on = accentOn(context)
        val off = OFF_COLOR
        setOnClickPendingIntent(R.id.widget_shuffle, pendingIntents.shuffle)
        setInt(R.id.widget_shuffle, "setColorFilter", if (state.isShuffled) on else off)
        setOnClickPendingIntent(R.id.widget_repeat, pendingIntents.repeat)
        setImageViewResource(
            R.id.widget_repeat,
            if (state.repeatMode == RepeatMode.TRACK) R.drawable.ak_w_repeat_one
            else R.drawable.ak_w_repeat,
        )
        setInt(
            R.id.widget_repeat,
            "setColorFilter",
            if (state.repeatMode == RepeatMode.NONE) off else on,
        )
        return this
    }

    companion object {
        /**
         * Broadcast when [WidgetProvider] desires to update it's widget with new information.
         * Responsible background tasks should intercept this and relay the message to
         * [WidgetComponent].
         */
        const val ACTION_WIDGET_UPDATE = BuildConfig.APPLICATION_ID + ".action.WIDGET_UPDATE"

        /** Zinc 500, for shuffle/repeat when off. */
        private const val OFF_COLOR = 0xFF71717A.toInt()

        // Light theme: zinc 900 title, zinc 600 artist, zinc 800 prev/next, white play icon.
        private const val LIGHT_TEXT = 0xFF18181B.toInt()
        private const val LIGHT_SECONDARY = 0xFF52525B.toInt()
        private const val LIGHT_ICON = 0xFF27272A.toInt()
        private const val LIGHT_ON_PLAY = 0xFFFFFFFF.toInt()
    }
}
