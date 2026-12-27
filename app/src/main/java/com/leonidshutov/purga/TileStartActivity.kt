package com.leonidshutov.purga

import android.app.Activity
import android.os.Build
import android.os.Bundle
import timber.log.Timber

/**
 * Trampoline activity launched by [PurgaTileService] via `startActivityAndCollapse()`
 * so playback and [ForegroundService] start from a foreground activity context.
 * This avoids Android 12–14+ `mAllowStartForeground false` rejections when tapping
 * the Quick Settings tile while the app is in the background or cold-started.
 */
class TileStartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        suppressTransitions()

        val appContext = applicationContext
        SoundManager.initialize(LanguageManager.applyLocale(appContext))
        if (!SoundManager.isAnySoundPlaying()) {
            Timber.d("TileStartActivity: starting playback from foreground context")
            val started = SoundManager.resumePlayers(appContext)
            if (!started && !SoundManager.playFavorites(appContext)) {
                SoundManager.playRandomMix(appContext)
            }
        }
        PurgaTileService.requestUpdate(appContext)
        finish()
        suppressTransitions()
    }

    private fun suppressTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
