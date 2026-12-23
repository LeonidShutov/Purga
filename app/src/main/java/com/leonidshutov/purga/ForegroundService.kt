package com.leonidshutov.purga

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import timber.log.Timber

class ForegroundService : Service() {

    companion object {
        const val ACTION_STOP_ALL = "STOP_ALL"
        const val ACTION_RESUME = "RESUME"
        const val ACTION_SYNC = "SYNC"
        private const val CHANNEL_ID = "purga_channel"
        private const val NOTIFICATION_ID = 1

        @Volatile
        var isRunning: Boolean = false
            private set

        fun sync(context: Context) {
            val appContext = context.applicationContext
            if (SoundManager.isAnySoundPlaying()) {
                val intent = Intent(appContext, ForegroundService::class.java).apply {
                    action = ACTION_SYNC
                }
                startForegroundSafely(appContext, intent)
            } else if (isRunning) {
                stop(appContext)
            }
        }

        fun startForegroundSafely(context: Context, intent: Intent) {
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (e: IllegalStateException) {
                Timber.w(e, "Unable to start foreground service in current app state")
            } catch (e: SecurityException) {
                Timber.w(e, "Missing permission to start foreground service")
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            if (isRunning) {
                appContext.stopService(Intent(appContext, ForegroundService::class.java))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        SoundManager.initialize(LanguageManager.applyLocale(applicationContext))
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!SoundManager.isAnySoundPlaying()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        when (intent?.action) {
            ACTION_STOP_ALL -> {
                Timber.d("Stop All action received in service")
                SoundManager.stopAllPlayers(applicationContext, stopService = false)
                val notification = createNotification(isPlaying = false)
                // Detach foreground service so no idle FGS stays pinned while paused,
                // keeping the notification with a Play button for quick resume.
                stopForeground(STOP_FOREGROUND_DETACH)
                runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
                    .onFailure { e -> Timber.w(e, "Failed to update paused notification") }
                stopSelf()
            }
            ACTION_RESUME -> {
                Timber.d("Resume action received in service")
                SoundManager.resumePlayers(applicationContext, syncService = false)
                val isPlaying = SoundManager.isAnySoundPlaying()
                val notification = createNotification(isPlaying = isPlaying)
                if (!promoteToForeground(notification)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!isPlaying) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            ACTION_SYNC -> {
                val isPlaying = SoundManager.isAnySoundPlaying()
                val notification = createNotification(isPlaying = isPlaying)
                if (!promoteToForeground(notification)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!isPlaying) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            else -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground(notification: Notification): Boolean {
        return try {
            startForeground(NOTIFICATION_ID, notification, FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            true
        } catch (e: IllegalStateException) {
            Timber.w(e, "Failed to promote ForegroundService")
            false
        } catch (e: SecurityException) {
            Timber.w(e, "Missing permission to promote ForegroundService")
            false
        }
    }

    private fun createNotificationChannel() {
        val localizedContext = LanguageManager.applyLocale(this)
        val channel = NotificationChannel(
            CHANNEL_ID,
            localizedContext.getString(R.string.notification_channel_playback),
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
        Timber.d("Notification channel created")
    }

    private fun createNotification(isPlaying: Boolean): Notification {
        val localizedContext = LanguageManager.applyLocale(this)
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val actionIntent = Intent(this, NotificationActionReceiver::class.java).apply {
            action = if (isPlaying) ACTION_STOP_ALL else ACTION_RESUME
        }
        val actionPendingIntent = PendingIntent.getBroadcast(
            this,
            1,
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val action = NotificationCompat.Action(
            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
            if (isPlaying) localizedContext.getString(R.string.pause) else localizedContext.getString(R.string.play),
            actionPendingIntent
        )

        val contentText = if (isPlaying) {
            localizedContext.getString(R.string.playing_nature_sounds)
        } else {
            localizedContext.getString(R.string.pause)
        }

        return NotificationCompat.Builder(localizedContext, CHANNEL_ID)
            .setContentTitle(localizedContext.getString(R.string.app_name))
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .addAction(action)
            .setOngoing(isPlaying)
            .build()
    }
}
