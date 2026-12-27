package com.leonidshutov.purga

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import timber.log.Timber

class ForegroundService : Service() {

    companion object {
        const val ACTION_PAUSE = "PAUSE"
        const val ACTION_STOP_ALL = "STOP_ALL"
        const val ACTION_RESUME = "RESUME"
        const val ACTION_SYNC = "SYNC"
        const val ACTION_REFRESH = "REFRESH"
        const val ACTION_ADD_TIMER_15 = "ADD_TIMER_15"
        private const val CUSTOM_ACTION_ADD_15 = "com.leonidshutov.purga.ADD_TIMER_15"
        private const val CHANNEL_ID = "purga_channel"
        internal const val NOTIFICATION_ID = 1
        private const val ARTWORK_SIZE_PX = 256
        internal const val PAUSED_FGS_TIMEOUT_MS = 10 * 60 * 1000L

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var instance: ForegroundService? = null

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

        fun refreshNotification(context: Context) {
            val service = instance
            if (service != null && SoundManager.isAnySoundPlaying()) {
                service.updateNotification(isPlaying = true)
            } else if (SoundManager.isAnySoundPlaying()) {
                sync(context)
            }
        }

        fun showPausedNotification(context: Context) {
            val appContext = context.applicationContext
            val service = instance
            if (service != null) {
                service.transitionToPausedNotification()
            } else if (SoundPreferences(appContext).getPlayingSounds().isNotEmpty()) {
                val intent = Intent(appContext, ForegroundService::class.java).apply {
                    action = ACTION_PAUSE
                }
                startForegroundSafely(appContext, intent)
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
            instance?.cancelNotification()
            if (isRunning) {
                appContext.stopService(Intent(appContext, ForegroundService::class.java))
            } else {
                val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.cancel(NOTIFICATION_ID)
            }
        }
    }

    private lateinit var mediaSession: MediaSession
    private var artworkBitmap: Bitmap? = null
    private var noisyReceiverRegistered = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pausedTimeoutRunnable = Runnable {
        if (!SoundManager.isAnySoundPlaying()) {
            Timber.d("Paused FGS timeout reached; detaching foreground service")
            stopForeground(STOP_FOREGROUND_DETACH)
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY &&
                SoundManager.isAnySoundPlaying()
            ) {
                Timber.d("Audio becoming noisy (headphones disconnected); pausing sounds")
                SoundManager.pauseAllPlayers(applicationContext, keepPausedNotification = true)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        instance = this
        SoundManager.initialize(LanguageManager.applyLocale(applicationContext))
        createNotificationChannel()
        artworkBitmap = renderArtworkBitmap()

        mediaSession = MediaSession(this, "PurgaMediaSession").apply {
            setSessionActivity(buildContentPendingIntent())
            registerMediaButtonReceiver(this)
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    Timber.d("MediaSession onPlay")
                    cancelPausedTimeout()
                    val started = SoundManager.resumePlayers(applicationContext, syncService = false)
                    if (started) {
                        val notification = updateMediaSessionAndBuildNotification(isPlaying = true)
                        if (!promoteToForeground(notification)) {
                            stopSelf()
                        }
                    }
                }

                override fun onPause() {
                    Timber.d("MediaSession onPause")
                    SoundManager.pauseAllPlayers(applicationContext, keepPausedNotification = true)
                }

                override fun onStop() {
                    Timber.d("MediaSession onStop")
                    cancelPausedTimeout()
                    SoundManager.stopAllPlayers(applicationContext, stopService = false)
                    cancelNotification()
                    this@apply.isActive = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }

                override fun onCustomAction(action: String, extras: android.os.Bundle?) {
                    if (action == CUSTOM_ACTION_ADD_15) {
                        Timber.d("MediaSession custom action +15 min timer")
                        SoundManager.addSleepTimerMinutes(15, applicationContext)
                        updateNotification(isPlaying = SoundManager.isAnySoundPlaying())
                    }
                }
            })
        }

        registerNoisyReceiver()
    }

    override fun onDestroy() {
        cancelPausedTimeout()
        unregisterNoisyReceiver()
        if (::mediaSession.isInitialized) {
            mediaSession.isActive = false
            mediaSession.release()
        }
        artworkBitmap?.recycle()
        artworkBitmap = null
        if (instance === this) {
            instance = null
        }
        isRunning = false
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val removedComponent = rootIntent?.component?.className
        if (removedComponent != null && removedComponent != MainActivity::class.java.name) {
            Timber.d("Ignoring onTaskRemoved for non-main task: $removedComponent")
            super.onTaskRemoved(rootIntent)
            return
        }
        Timber.d("App task removed from recents; stopping playback and service.")
        cancelPausedTimeout()
        SoundManager.stopAllPlayers(applicationContext, stopService = false)
        cancelNotification()
        if (::mediaSession.isInitialized) {
            mediaSession.isActive = false
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()

        when (intent?.action) {
            ACTION_ADD_TIMER_15 -> {
                Timber.d("+15 min timer action received in service")
                SoundManager.addSleepTimerMinutes(15, applicationContext)
                if (SoundManager.isAnySoundPlaying()) {
                    cancelPausedTimeout()
                    val notification = updateMediaSessionAndBuildNotification(isPlaying = true)
                    if (!promoteToForeground(notification)) {
                        stopSelf()
                    }
                } else {
                    transitionToPausedNotification()
                }
            }
            ACTION_PAUSE -> {
                Timber.d("Pause action received in service")
                SoundManager.pauseAllPlayers(
                    applicationContext,
                    keepPausedNotification = false,
                    updateService = false
                )
                transitionToPausedNotification()
            }
            ACTION_STOP_ALL -> {
                Timber.d("Stop All action received in service")
                cancelPausedTimeout()
                SoundManager.stopAllPlayers(applicationContext, stopService = false)
                cancelNotification()
                mediaSession.isActive = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_RESUME -> {
                Timber.d("Resume action received in service")
                cancelPausedTimeout()
                val isPlaying = SoundManager.resumePlayers(applicationContext, syncService = false)
                val notification = updateMediaSessionAndBuildNotification(isPlaying = isPlaying)
                if (!promoteToForeground(notification)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!isPlaying) {
                    cancelNotification()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            ACTION_SYNC, ACTION_REFRESH -> {
                cancelPausedTimeout()
                val isPlaying = SoundManager.isAnySoundPlaying()
                val notification = updateMediaSessionAndBuildNotification(isPlaying = isPlaying)
                if (!promoteToForeground(notification)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!isPlaying) {
                    cancelNotification()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            else -> {
                cancelPausedTimeout()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun updateNotification(isPlaying: Boolean) {
        val notification = updateMediaSessionAndBuildNotification(isPlaying = isPlaying)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            manager.notify(NOTIFICATION_ID, notification)
        }.onFailure { e ->
            Timber.w(e, "Failed to update notification")
        }
    }

    private fun transitionToPausedNotification() {
        if (SoundManager.getDisplaySoundLabels(this).isEmpty()) {
            cancelPausedTimeout()
            cancelNotification()
            if (::mediaSession.isInitialized) {
                mediaSession.isActive = false
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val notification = updateMediaSessionAndBuildNotification(isPlaying = false)
        // Stay in foreground while paused (matching Media3 MediaSessionService's 10-minute
        // grace period) so Android doesn't kill the service as idle after ~60 seconds.
        // After PAUSED_FGS_TIMEOUT_MS, detach cleanly; MediaButtonReceiver still handles Play keys.
        if (!promoteToForeground(notification)) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            runCatching {
                manager.notify(NOTIFICATION_ID, notification)
            }.onFailure { e ->
                Timber.w(e, "Failed to post paused media notification")
            }
        }
        schedulePausedTimeout()
    }

    private fun schedulePausedTimeout() {
        mainHandler.removeCallbacks(pausedTimeoutRunnable)
        mainHandler.postDelayed(pausedTimeoutRunnable, PAUSED_FGS_TIMEOUT_MS)
    }

    private fun cancelPausedTimeout() {
        mainHandler.removeCallbacks(pausedTimeoutRunnable)
    }

    private fun registerMediaButtonReceiver(session: MediaSession) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                session.setMediaButtonBroadcastReceiver(
                    ComponentName(this, MediaButtonReceiver::class.java)
                )
            } else {
                val mediaButtonIntent = Intent(this, MediaButtonReceiver::class.java).apply {
                    action = Intent.ACTION_MEDIA_BUTTON
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    this,
                    5,
                    mediaButtonIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                @Suppress("DEPRECATION")
                session.setMediaButtonReceiver(pendingIntent)
            }
        }.onFailure { e ->
            Timber.w(e, "Unable to register MediaButtonReceiver on MediaSession")
        }
    }

    private fun cancelNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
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
        ).apply {
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    private fun buildContentPendingIntent(): PendingIntent {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildActionPendingIntent(requestCode: Int, action: String): PendingIntent {
        val actionIntent = Intent(this, NotificationActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            this,
            requestCode,
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun updateMediaSessionAndBuildNotification(isPlaying: Boolean): Notification {
        val localizedContext = LanguageManager.applyLocale(this)
        val soundLabels = SoundManager.getDisplaySoundLabels(this)
        val title = if (soundLabels.isNotEmpty()) {
            soundLabels.joinToString(", ")
        } else {
            localizedContext.getString(R.string.app_name)
        }

        val timerSeconds = SoundManager.remainingTimeSeconds.value
        val subtitle = buildSubtitle(localizedContext, isPlaying, soundLabels.size, timerSeconds)
        val appName = localizedContext.getString(R.string.app_name)

        val playbackActions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP

        val contentIntent = buildContentPendingIntent()
        mediaSession.setSessionActivity(contentIntent)
        mediaSession.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitle)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, appName)
                .apply {
                    artworkBitmap?.let { bmp ->
                        putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bmp)
                        putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, bmp)
                    }
                }
                .build()
        )
        val addTimerLabel = localizedContext.getString(R.string.notification_add_timer_15)
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setActions(playbackActions)
                .setState(
                    if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    if (isPlaying) 1.0f else 0.0f
                )
                .addCustomAction(
                    PlaybackState.CustomAction.Builder(
                        CUSTOM_ACTION_ADD_15,
                        addTimerLabel,
                        R.drawable.ic_sleep_timer
                    ).build()
                )
                .build()
        )
        mediaSession.isActive = isPlaying || soundLabels.isNotEmpty()

        val playPauseAction = Notification.Action.Builder(
            Icon.createWithResource(
                this,
                if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
            ),
            if (isPlaying) localizedContext.getString(R.string.pause) else localizedContext.getString(R.string.play),
            buildActionPendingIntent(1, if (isPlaying) ACTION_PAUSE else ACTION_RESUME)
        ).build()

        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_stop),
            localizedContext.getString(R.string.stop),
            buildActionPendingIntent(2, ACTION_STOP_ALL)
        ).build()

        val addTimerAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_sleep_timer),
            addTimerLabel,
            buildActionPendingIntent(4, ACTION_ADD_TIMER_15)
        ).build()

        val mediaStyle = Notification.MediaStyle()
            .setMediaSession(mediaSession.sessionToken)
            .setShowActionsInCompactView(0, 1)

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSubText(appName)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(artworkBitmap)
            .setContentIntent(contentIntent)
            .setDeleteIntent(buildActionPendingIntent(3, ACTION_STOP_ALL))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(isPlaying)
            .addAction(playPauseAction)
            .addAction(stopAction)
            .addAction(addTimerAction)
            .setStyle(mediaStyle)
            .build()
    }

    private fun buildSubtitle(
        localizedContext: Context,
        isPlaying: Boolean,
        soundCount: Int,
        timerSeconds: Int?
    ): String {
        val baseStatus = when {
            !isPlaying -> localizedContext.getString(R.string.pause)
            soundCount > 1 -> localizedContext.resources.getQuantityString(
                R.plurals.playing_sounds_count,
                soundCount,
                soundCount
            )
            else -> localizedContext.getString(R.string.playing_nature_sounds)
        }
        return if (timerSeconds != null && timerSeconds > 0) {
            val minutesLeft = (timerSeconds + 59) / 60
            localizedContext.getString(R.string.notification_timer_suffix, baseStatus, minutesLeft)
        } else {
            baseStatus
        }
    }

    private fun renderArtworkBitmap(): Bitmap? {
        val drawable = ContextCompat.getDrawable(this, R.drawable.ic_media_artwork) ?: return null
        val bitmap = createBitmap(ARTWORK_SIZE_PX, ARTWORK_SIZE_PX)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun registerNoisyReceiver() {
        if (!noisyReceiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (noisyReceiverRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
                .onFailure { e -> Timber.w(e, "Ignoring receiver unregister error") }
            noisyReceiverRegistered = false
        }
    }
}
