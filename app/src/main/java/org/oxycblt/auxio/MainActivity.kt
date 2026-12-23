/*
 * Copyright (c) 2021 Auxio Project
 * MainActivity.kt is part of Auxio.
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

package org.oxycblt.auxio

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import coil3.ImageLoader
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.oxycblt.auxio.compose.AppRoot
import org.oxycblt.auxio.compose.LocalImageLoader
import org.oxycblt.auxio.compose.ThemeMode
import org.oxycblt.auxio.compose.UiPrefs
import org.oxycblt.auxio.compose.theme.DarkColors
import org.oxycblt.auxio.compose.theme.LightColors
import org.oxycblt.auxio.compose.theme.ZTheme
import org.oxycblt.auxio.music.MusicRepository
import org.oxycblt.auxio.playback.PlaybackViewModel
import org.oxycblt.auxio.playback.state.DeferredPlayback
import timber.log.Timber as L

/** The single activity hosting the Compose UI. All playback lives in [AuxioService]. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val playbackModel: PlaybackViewModel by viewModels()
    @Inject lateinit var imageLoader: ImageLoader
    @Inject lateinit var musicRepository: MusicRepository

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        UiPrefs.init(this)
        applyTheme(UiPrefs.theme.isLight(this))
        super.onCreate(savedInstanceState)
        // The service only comes up after the first frame. Have the library ready by then.
        lifecycleScope.launch(Dispatchers.IO) { musicRepository.preload() }
        setContent {
            val light = UiPrefs.theme.isLight(isSystemInDarkTheme())
            LaunchedEffect(light) { applyTheme(light) }
            CompositionLocalProvider(LocalImageLoader provides imageLoader) {
                ZTheme(light) { AppRoot() }
            }
        }
        requestNotificationPermission()
        L.d("Activity created")
    }

    /** System bar icons and the window behind Compose follow the theme. */
    private fun applyTheme(light: Boolean) {
        val bars =
            if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            else SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.setBackgroundDrawable(
            ColorDrawable((if (light) LightColors else DarkColors).bg.toArgb()),
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The activity handles uiMode itself (no recreation); the widget has to be told.
        if (UiPrefs.theme == ThemeMode.SYSTEM) UiPrefs.refreshWidget()
    }

    override fun onResume() {
        super.onResume()

        startService(
            Intent(this, AuxioService::class.java)
                .setAction(AuxioService.ACTION_START)
                .putExtra(AuxioService.INTENT_KEY_START_ID, IntegerTable.START_ID_ACTIVITY),
        )

        if (!startIntentAction(intent)) {
            // No intent action to do, just restore the previously saved state.
            playbackModel.playDeferred(DeferredPlayback.RestoreState(false))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        startIntentAction(intent)
    }

    private fun requestNotificationPermission() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /**
     * Transform an [Intent] given to [MainActivity] into a [DeferredPlayback] that can be used in
     * the playback system.
     *
     * @return true If the analogous [DeferredPlayback] to the given [Intent] was started, false
     *   otherwise.
     */
    private fun startIntentAction(intent: Intent?): Boolean {
        if (intent == null) {
            return false
        }

        if (intent.getBooleanExtra(KEY_INTENT_USED, false)) {
            // onResume can run multiple times; don't override the original action with a
            // RestoreState action.
            return true
        }
        intent.putExtra(KEY_INTENT_USED, true)

        val action =
            when (intent.action) {
                Intent.ACTION_VIEW -> DeferredPlayback.Open(intent.data ?: return false)
                Auxio.INTENT_KEY_SHORTCUT_SHUFFLE -> DeferredPlayback.ShuffleAll
                else -> return false
            }
        L.d("Translated intent to $action")
        playbackModel.playDeferred(action)
        return true
    }

    private companion object {
        const val KEY_INTENT_USED = BuildConfig.APPLICATION_ID + ".key.FILE_INTENT_USED"
    }
}
