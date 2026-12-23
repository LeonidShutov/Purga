package com.leonidshutov.purga

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ForegroundService.ACTION_STOP_ALL -> {
                Timber.d("Stop All action received")
                val stopIntent = Intent(context, ForegroundService::class.java).apply {
                    action = ForegroundService.ACTION_STOP_ALL
                }
                ForegroundService.startForegroundSafely(context, stopIntent)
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
