package com.leonidshutov.purga

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            ForegroundService.ACTION_ADD_TIMER_15 -> {
                Timber.d("+15 min timer action received")
                val timerIntent = Intent(context, ForegroundService::class.java).apply {
                    this.action = ForegroundService.ACTION_ADD_TIMER_15
                }
                deliverOrFallback(context, timerIntent) {
                    SoundManager.initialize(LanguageManager.applyLocale(context.applicationContext))
                    SoundManager.addSleepTimerMinutes(15, context.applicationContext)
                }
            }
            ForegroundService.ACTION_PAUSE -> {
                Timber.d("Pause action received")
                val pauseIntent = Intent(context, ForegroundService::class.java).apply {
                    this.action = ForegroundService.ACTION_PAUSE
                }
                deliverOrFallback(context, pauseIntent) {
                    ForegroundService.startForegroundSafely(context, pauseIntent)
                }
            }
            ForegroundService.ACTION_STOP_ALL -> {
                Timber.d("Stop All action received")
                val stopIntent = Intent(context, ForegroundService::class.java).apply {
                    this.action = ForegroundService.ACTION_STOP_ALL
                }
                deliverOrFallback(context, stopIntent) {
                    SoundManager.stopAllPlayers(context.applicationContext, stopService = false)
                    val manager = context.applicationContext
                        .getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.cancel(ForegroundService.NOTIFICATION_ID)
                }
            }
            ForegroundService.ACTION_RESUME -> {
                Timber.d("Resume action received")
                val resumeIntent = Intent(context, ForegroundService::class.java).apply {
                    this.action = ForegroundService.ACTION_RESUME
                }
                ForegroundService.startForegroundSafely(context, resumeIntent)
            }
        }
    }

    private fun deliverOrFallback(context: Context, intent: Intent, fallback: () -> Unit) {
        if (!ForegroundService.isRunning) {
            fallback()
            return
        }
        runCatching { context.startService(intent) }
            .onFailure { e ->
                Timber.w(e, "Unable to deliver action=${intent.action} to service; using fallback")
                fallback()
            }
    }
}
