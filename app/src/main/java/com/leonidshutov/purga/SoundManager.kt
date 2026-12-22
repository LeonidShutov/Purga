package com.leonidshutov.purga

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.MediaPlayer
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber

object SoundManager {
    private const val TIMER_NOTIFICATION_ID = 2
    private const val TIMER_CHANNEL_ID = "timer_channel"

    private val _mediaPlayersMap = mutableStateMapOf<Int, ButtonData>()
    val mediaPlayersMap: Map<Int, ButtonData> get() = _mediaPlayersMap

    private val _remainingTimeSeconds = mutableStateOf<Int?>(null)
    val remainingTimeSeconds: State<Int?> get() = _remainingTimeSeconds

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private var isInitialized = false

    fun initialize(context: Context) {
        if (isInitialized) {
            refreshLabels(context)
            return
        }
        Timber.d("Initializing SoundManager")
        val appContext = context.applicationContext
        val soundResources = loadSoundResources(context)
        soundResources.forEach { (rawResourceId, fileName, label) ->
            try {
                val mediaPlayer = MediaPlayer.create(appContext, rawResourceId)
                if (mediaPlayer != null) {
                    mediaPlayer.isLooping = true
                    _mediaPlayersMap[rawResourceId] = ButtonData(
                        mediaPlayer = mediaPlayer,
                        context = appContext,
                        rawResourceId = rawResourceId,
                        fileName = fileName,
                        label = label
                    )
                    Timber.d("Initialized MediaPlayer for: $fileName")
                } else {
                    Timber.e("Failed to create MediaPlayer for: $fileName")
                }
            } catch (e: Exception) {
                Timber.e(e, "Error initializing MediaPlayer for: $fileName")
            }
        }
        isInitialized = true
    }

    fun refreshLabels(context: Context) {
        _mediaPlayersMap.entries.toList().forEach { (rawResourceId, buttonData) ->
            val updatedLabel = resolveLabel(context, buttonData.fileName)
            if (buttonData.label != updatedLabel) {
                _mediaPlayersMap[rawResourceId] = buttonData.copy(label = updatedLabel)
            }
        }
    }

    private fun resolveLabel(context: Context, fileName: String): String {
        val labelResId = context.resources.getIdentifier("sound_${fileName}", "string", context.packageName)
        return if (labelResId != 0) context.getString(labelResId) else fileName
    }

    private fun loadSoundResources(context: Context): List<Triple<Int, String, String>> {
        val soundResources = mutableListOf<Triple<Int, String, String>>()
        val rawClass = R.raw::class.java
        val rawFields = rawClass.fields

        for (field in rawFields) {
            try {
                if (java.lang.reflect.Modifier.isStatic(field.modifiers)) {
                    val resourceId = field.getInt(null)
                    val fileName = context.resources.getResourceEntryName(resourceId)
                    if (fileName == "keep") continue // Ignore keep.xml

                    val label = resolveLabel(context, fileName)
                    Timber.d("Loaded sound: resourceId=$resourceId, fileName=$fileName, label=$label")
                    soundResources.add(Triple(resourceId, fileName, label))
                }
            } catch (e: Exception) {
                Timber.e(e, "Error loading sound resource from field: ${field.name}")
            }
        }
        return soundResources.sortedBy { it.second }
    }

    fun getButtonData(resourceId: Int): ButtonData? = _mediaPlayersMap[resourceId]

    fun isAnySoundPlaying(): Boolean = _mediaPlayersMap.values.any { it.isPlaying.value }

    private fun getCurrentlyPlayingIds(): Set<Int> =
        _mediaPlayersMap.values
            .filter { it.isPlaying.value }
            .map { it.rawResourceId }
            .toSet()

    fun pauseSound(buttonData: ButtonData, context: Context) {
        val appContext = context.applicationContext
        runCatching {
            buttonData.lastPosition = buttonData.mediaPlayer.currentPosition
            if (buttonData.mediaPlayer.isPlaying) {
                buttonData.mediaPlayer.pause()
            }
        }.onFailure { e ->
            Timber.e(e, "Error pausing MediaPlayer for: ${buttonData.fileName}")
        }
        buttonData.isPlaying.value = false
        SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingIds())
        ForegroundService.sync(appContext)
    }

    fun stopAllPlayers(context: Context, stopService: Boolean = true) {
        Timber.d("stopAllPlayers called")
        val appContext = context.applicationContext
        val currentlyPlayingIds = getCurrentlyPlayingIds()
        if (currentlyPlayingIds.isNotEmpty()) {
            // Preserve the last active sound set so Play/Resume restores them.
            SoundPreferences(appContext).savePlayingSounds(currentlyPlayingIds)
        }

        _mediaPlayersMap.values.forEach { buttonData ->
            runCatching {
                if (buttonData.isPlaying.value || buttonData.mediaPlayer.isPlaying) {
                    buttonData.mediaPlayer.pause()
                }
                buttonData.mediaPlayer.seekTo(0)
            }.onFailure { e ->
                Timber.w(e, "Ignoring MediaPlayer state error on stop for: ${buttonData.fileName}")
            }
            buttonData.isPlaying.value = false
            buttonData.lastPosition = 0
        }

        if (stopService) {
            ForegroundService.stop(appContext)
        }
    }

    fun resumePlayers(context: Context, syncService: Boolean = true) {
        val appContext = context.applicationContext
        val soundPreferences = SoundPreferences(appContext)
        val playingSounds = soundPreferences.getPlayingSounds()
        playingSounds.forEach { soundId ->
            _mediaPlayersMap[soundId]?.let { buttonData ->
                prepareAndStartMediaPlayer(buttonData, appContext, syncService = false)
            }
        }
        if (syncService && isAnySoundPlaying()) {
            ForegroundService.sync(appContext)
        }
    }

    fun prepareAndStartMediaPlayer(
        buttonData: ButtonData,
        context: Context,
        syncService: Boolean = true
    ) {
        val appContext = context.applicationContext
        val mediaPlayer = buttonData.mediaPlayer
        val rawResourceId = buttonData.rawResourceId

        try {
            mediaPlayer.reset()
            appContext.resources.openRawResourceFd(rawResourceId).use { rawFileDescriptor ->
                mediaPlayer.setDataSource(
                    rawFileDescriptor.fileDescriptor,
                    rawFileDescriptor.startOffset,
                    rawFileDescriptor.length
                )
                mediaPlayer.prepare()
                mediaPlayer.isLooping = true
                mediaPlayer.setVolume(buttonData.volume, buttonData.volume)
                if (buttonData.lastPosition > 0) {
                    mediaPlayer.seekTo(buttonData.lastPosition)
                }
                mediaPlayer.start()
                buttonData.isPlaying.value = true
            }
            SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingIds())
            if (syncService) {
                ForegroundService.sync(appContext)
            }
        } catch (e: Exception) {
            Timber.e(e, "Error preparing or starting MediaPlayer for: ${buttonData.fileName}")
        }
    }

    fun startSleepTimer(minutes: Int, context: Context) {
        if (minutes <= 0) return
        val appContext = context.applicationContext
        timerJob?.cancel()
        _remainingTimeSeconds.value = minutes * 60
        timerJob = scope.launch {
            while ((_remainingTimeSeconds.value ?: 0) > 0) {
                delay(1000L)
                val current = _remainingTimeSeconds.value ?: break
                if (current > 0) {
                    _remainingTimeSeconds.value = current - 1
                }
            }
            _remainingTimeSeconds.value = null
            stopAllPlayers(appContext)
            showTimerEndNotification(appContext)
        }
    }

    fun cancelSleepTimer() {
        timerJob?.cancel()
        timerJob = null
        _remainingTimeSeconds.value = null
    }

    private fun showTimerEndNotification(context: Context) {
        val localizedContext = LanguageManager.applyLocale(context)
        val notificationManager =
            localizedContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            TIMER_CHANNEL_ID,
            "Timer Notifications",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            enableVibration(false)
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(localizedContext, TIMER_CHANNEL_ID)
            .setContentTitle(localizedContext.getString(R.string.app_name))
            .setContentText(localizedContext.getString(R.string.sleep_timer_ended))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setSound(null)
            .setVibrate(null)
            .build()

        notificationManager.notify(TIMER_NOTIFICATION_ID, notification)
    }
}
