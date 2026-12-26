package com.leonidshutov.purga

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import timber.log.Timber

/**
 * Handles headset and hardware media button broadcasts even after
 * [ForegroundService] has detached or been stopped by the OS while idle.
 */
class MediaButtonReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MEDIA_BUTTON) return

        val keyEvent: KeyEvent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }

        if (keyEvent == null || keyEvent.action != KeyEvent.ACTION_DOWN || keyEvent.repeatCount != 0) {
            return
        }

        val appContext = context.applicationContext
        when (keyEvent.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                Timber.d("MediaButtonReceiver: PLAY")
                startServiceAction(appContext, ForegroundService.ACTION_RESUME, foreground = true)
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                Timber.d("MediaButtonReceiver: PAUSE")
                if (SoundManager.isAnySoundPlaying() || ForegroundService.isRunning) {
                    startServiceAction(appContext, ForegroundService.ACTION_PAUSE, foreground = false)
                }
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                if (SoundManager.isAnySoundPlaying()) {
                    Timber.d("MediaButtonReceiver: PLAY_PAUSE -> PAUSE")
                    startServiceAction(appContext, ForegroundService.ACTION_PAUSE, foreground = false)
                } else {
                    Timber.d("MediaButtonReceiver: PLAY_PAUSE -> RESUME")
                    startServiceAction(appContext, ForegroundService.ACTION_RESUME, foreground = true)
                }
            }
            KeyEvent.KEYCODE_MEDIA_STOP -> {
                Timber.d("MediaButtonReceiver: STOP")
                if (SoundManager.isAnySoundPlaying() || ForegroundService.isRunning) {
                    startServiceAction(appContext, ForegroundService.ACTION_STOP_ALL, foreground = false)
                }
            }
        }
    }

    private fun startServiceAction(context: Context, action: String, foreground: Boolean) {
        val serviceIntent = Intent(context, ForegroundService::class.java).apply {
            this.action = action
        }
        if (foreground) {
            ForegroundService.startForegroundSafely(context, serviceIntent)
        } else {
            runCatching { context.startService(serviceIntent) }
                .onFailure { e -> Timber.w(e, "Unable to deliver media button action=$action") }
        }
    }
}
