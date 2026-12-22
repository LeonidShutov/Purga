package com.leonidshutov.purga

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import timber.log.Timber

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ForegroundService.ACTION_STOP_ALL -> {
                Timber.d("Stop All action received")
                val stopIntent = Intent(context, ForegroundService::class.java).apply {
                    action = ForegroundService.ACTION_STOP_ALL
                }
                ContextCompat.startForegroundService(context, stopIntent)
            }
            ForegroundService.ACTION_RESUME -> {
                Timber.d("Resume action received")
                val resumeIntent = Intent(context, ForegroundService::class.java).apply {
                    action = ForegroundService.ACTION_RESUME
                }
                ContextCompat.startForegroundService(context, resumeIntent)
            }
        }
    }
}
