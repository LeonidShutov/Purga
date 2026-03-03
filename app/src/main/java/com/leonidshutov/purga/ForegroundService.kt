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
import timber.log.Timber

class ForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SoundManager.initialize(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "STOP_ALL" -> {
                Timber.d("Stop All action received in service")
                SoundManager.stopAllPlayers(applicationContext)
                updateNotification(isPlaying = false)
            }
            "RESUME" -> {
                Timber.d("Resume action received in service")
                SoundManager.resumePlayers(applicationContext)
                updateNotification(isPlaying = true)
            }
            else -> {
                createNotificationChannel()
                val notification = createNotification(isPlaying = true)
                startForeground(1, notification, FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                Timber.d("Foreground service started with notification")

                val soundResourceIds = intent?.getIntegerArrayListExtra("soundResourceIds")
                soundResourceIds?.forEach { resourceId ->
                    SoundManager.getButtonData(resourceId)?.let { buttonData ->
                        SoundManager.prepareAndStartMediaPlayer(buttonData, applicationContext)
                    }
                }
            }
        }
        return START_STICKY
    }

    private fun updateNotification(isPlaying: Boolean) {
        val notification = createNotification(isPlaying)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(1, notification)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            "purga_channel",
            "Purga",
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
        Timber.d("Notification channel created")
    }

    private fun createNotification(isPlaying: Boolean): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val actionIntent = Intent(this, NotificationActionReceiver::class.java).apply {
            action = if (isPlaying) "STOP_ALL" else "RESUME"
        }
        val actionPendingIntent = PendingIntent.getBroadcast(this, 1, actionIntent, PendingIntent.FLAG_IMMUTABLE)
        val action = NotificationCompat.Action(
            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
            if (isPlaying) getString(R.string.pause) else getString(R.string.play),
            actionPendingIntent
        )

        return NotificationCompat.Builder(this, "purga_channel")
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.playing_nature_sounds))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .addAction(action)
            .setOngoing(true)
            .build()
    }
}
