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
                ContextCompat.startForegroundService(appContext, intent)
            } else if (isRunning) {
                stop(appContext)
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
        when (intent?.action) {
            ACTION_STOP_ALL -> {
                Timber.d("Stop All action received in service")
                SoundManager.stopAllPlayers(applicationContext, stopService = false)
                val notification = createNotification(isPlaying = false)
                startForeground(NOTIFICATION_ID, notification, FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            }
            ACTION_RESUME -> {
                Timber.d("Resume action received in service")
                SoundManager.resumePlayers(applicationContext, syncService = false)
                val isPlaying = SoundManager.isAnySoundPlaying()
                val notification = createNotification(isPlaying = isPlaying)
                startForeground(NOTIFICATION_ID, notification, FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                if (!isPlaying) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            ACTION_SYNC -> {
                val isPlaying = SoundManager.isAnySoundPlaying()
                val notification = createNotification(isPlaying = isPlaying)
                startForeground(NOTIFICATION_ID, notification, FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                if (!isPlaying) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            else -> {
                val soundResourceIds = intent?.getIntegerArrayListExtra("soundResourceIds")
                soundResourceIds?.forEach { resourceId ->
                    SoundManager.getButtonData(resourceId)?.let { buttonData ->
                        SoundManager.prepareAndStartMediaPlayer(
                            buttonData,
                            applicationContext,
                            syncService = false
                        )
                    }
                }
                val isPlaying = SoundManager.isAnySoundPlaying()
                val notification = createNotification(isPlaying = isPlaying)
                startForeground(NOTIFICATION_ID, notification, FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                Timber.d("Foreground service started with notification (isPlaying=$isPlaying)")
                if (!isPlaying) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Purga",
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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .addAction(action)
            .setOngoing(isPlaying)
            .build()
    }
}
