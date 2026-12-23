package com.leonidshutov.purga

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ForegroundService.ACTION_ADD_TIMER_15 -> {
                Timber.d("+15 min timer action received")
                val timerIntent = Intent(context, ForegroundService::class.java).apply {
                    action = ForegroundService.ACTION_ADD_TIMER_15
                }
                runCatching { context.startService(timerIntent) }
                    .onFailure { e -> Timber.w(e, "Unable to deliver +15 min timer action") }
            }
            ForegroundService.ACTION_PAUSE -> {
                Timber.d("Pause action received")
                val pauseIntent = Intent(context, ForegroundService::class.java).apply {
                    action = ForegroundService.ACTION_PAUSE
                }
                runCatching { context.startService(pauseIntent) }
                    .onFailure { e -> Timber.w(e, "Unable to deliver pause action") }
            }
            ForegroundService.ACTION_STOP_ALL -> {
                Timber.d("Stop All action received")
                val stopIntent = Intent(context, ForegroundService::class.java).apply {
                    action = ForegroundService.ACTION_STOP_ALL
                }
                runCatching { context.startService(stopIntent) }
                    .onFailure { e -> Timber.w(e, "Unable to deliver stop action") }
            }
            ForegroundService.ACTION_RESUME -> {
                Timber.d("Resume action received")
                val resumeIntent = Intent(context, ForegroundService::class.java).apply {
                    action = ForegroundService.ACTION_RESUME
                }
                ForegroundService.startForegroundSafely(context, resumeIntent)
            }
        }
    }
}
