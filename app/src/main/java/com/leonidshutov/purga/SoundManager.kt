package com.leonidshutov.purga

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.SystemClock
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

    private data class SoundEntry(
        val rawResourceId: Int,
        val fileName: String,
        val labelResId: Int
    )

    private val soundCatalog = listOf(
        SoundEntry(R.raw.animals_humpbackwhale, "animals_humpbackwhale", R.string.sound_animals_humpbackwhale),
        SoundEntry(R.raw.animals_humpbackwhale2, "animals_humpbackwhale2", R.string.sound_animals_humpbackwhale2),
        SoundEntry(R.raw.birds, "birds", R.string.sound_birds),
        SoundEntry(R.raw.birds2, "birds2", R.string.sound_birds2),
        SoundEntry(R.raw.birds3, "birds3", R.string.sound_birds3),
        SoundEntry(R.raw.birds_parrots, "birds_parrots", R.string.sound_birds_parrots),
        SoundEntry(R.raw.birds_seagulls, "birds_seagulls", R.string.sound_birds_seagulls),
        SoundEntry(R.raw.birds_snowgoose, "birds_snowgoose", R.string.sound_birds_snowgoose),
        SoundEntry(R.raw.forest_bonfire, "forest_bonfire", R.string.sound_forest_bonfire),
        SoundEntry(R.raw.forest_night, "forest_night", R.string.sound_forest_night),
        SoundEntry(R.raw.forest_rainforest, "forest_rainforest", R.string.sound_forest_rainforest),
        SoundEntry(R.raw.water_marsh, "water_marsh", R.string.sound_water_marsh),
        SoundEntry(R.raw.water_mountainstream, "water_mountainstream", R.string.sound_water_mountainstream),
        SoundEntry(R.raw.water_riverside, "water_riverside", R.string.sound_water_riverside),
        SoundEntry(R.raw.water_seacliffs, "water_seacliffs", R.string.sound_water_seacliffs),
        SoundEntry(R.raw.weather_blizzard, "weather_blizzard", R.string.sound_weather_blizzard),
        SoundEntry(R.raw.weather_blizzard2, "weather_blizzard2", R.string.sound_weather_blizzard2),
        SoundEntry(R.raw.weather_hail, "weather_hail", R.string.sound_weather_hail),
        SoundEntry(R.raw.weather_lakesounds, "weather_lakesounds", R.string.sound_weather_lakesounds),
        SoundEntry(R.raw.weather_thunder, "weather_thunder", R.string.sound_weather_thunder),
        SoundEntry(R.raw.weather_winter, "weather_winter", R.string.sound_weather_winter)
    )

    private val labelResByFileName = soundCatalog.associate { it.fileName to it.labelResId }

    private val audioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }

    private val _mediaPlayersMap = mutableStateMapOf<Int, ButtonData>()
    val mediaPlayersMap: Map<Int, ButtonData> get() = _mediaPlayersMap

    private val activePlayers = mutableMapOf<Int, MediaPlayer>()
    private val prepareGenerations = mutableMapOf<Int, Int>()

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
        Timber.d("Initializing SoundManager catalog (lazy MediaPlayer creation)")
        soundCatalog.forEach { entry ->
            val label = context.getString(entry.labelResId)
            _mediaPlayersMap[entry.rawResourceId] = ButtonData(
                rawResourceId = entry.rawResourceId,
                fileName = entry.fileName,
                label = label
            )
        }
        isInitialized = true
    }

    fun refreshLabels(context: Context) {
        var changed = false
        _mediaPlayersMap.entries.toList().forEach { (rawResourceId, buttonData) ->
            val updatedLabel = resolveLabel(context, buttonData.fileName)
            if (buttonData.label != updatedLabel) {
                _mediaPlayersMap[rawResourceId] = buttonData.copy(label = updatedLabel)
                changed = true
            }
        }
        if (changed && isAnySoundPlaying()) {
            ForegroundService.sync(context)
        }
    }

    private fun resolveLabel(context: Context, fileName: String): String {
        val labelResId = labelResByFileName[fileName] ?: return fileName
        return context.getString(labelResId)
    }

    fun getButtonData(resourceId: Int): ButtonData? = _mediaPlayersMap[resourceId]

    fun getButtonDataByFileName(fileName: String): ButtonData? =
        _mediaPlayersMap.values.firstOrNull { it.fileName == fileName }

    fun isAnySoundPlaying(): Boolean = _mediaPlayersMap.values.any { it.isPlaying.value }

    private fun getCurrentlyPlayingKeys(): Set<String> =
        _mediaPlayersMap.values
            .filter { it.isPlaying.value }
            .map { it.fileName }
            .toSet()

    fun setVolume(buttonData: ButtonData, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        buttonData.volume = clamped
        val player = activePlayers[buttonData.rawResourceId] ?: return
        runCatching {
            player.setVolume(clamped, clamped)
        }.onFailure { e ->
            Timber.w(e, "Ignoring volume update error for: ${buttonData.fileName}")
        }
    }

    private fun nextGeneration(resourceId: Int): Int {
        val next = (prepareGenerations[resourceId] ?: 0) + 1
        prepareGenerations[resourceId] = next
        return next
    }

    private fun releasePlayer(resourceId: Int) {
        val player = activePlayers.remove(resourceId) ?: return
        runCatching {
            player.setOnPreparedListener(null)
            player.setOnErrorListener(null)
            if (player.isPlaying) {
                player.stop()
            }
        }.onFailure { e ->
            Timber.w(e, "Ignoring MediaPlayer stop error for resourceId=$resourceId")
        }
        runCatching {
            player.release()
        }.onFailure { e ->
            Timber.w(e, "Ignoring MediaPlayer release error for resourceId=$resourceId")
        }
    }

    fun pauseSound(buttonData: ButtonData, context: Context) {
        val appContext = context.applicationContext
        val resourceId = buttonData.rawResourceId
        nextGeneration(resourceId)
        activePlayers[resourceId]?.let { player ->
            runCatching {
                buttonData.lastPosition = player.currentPosition
            }.onFailure { e ->
                Timber.w(e, "Ignoring currentPosition error while pausing: ${buttonData.fileName}")
            }
        }
        releasePlayer(resourceId)
        buttonData.isPlaying.value = false
        SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingKeys())
        ForegroundService.sync(appContext)
    }

    fun stopAllPlayers(
        context: Context,
        stopService: Boolean = true,
        cancelTimer: Boolean = true
    ) {
        Timber.d("stopAllPlayers called (stopService=$stopService, cancelTimer=$cancelTimer)")
        val appContext = context.applicationContext
        val currentlyPlayingKeys = getCurrentlyPlayingKeys()
        if (currentlyPlayingKeys.isNotEmpty()) {
            // Preserve the last active sound set so Play/Resume restores them.
            SoundPreferences(appContext).savePlayingSounds(currentlyPlayingKeys)
        }

        if (cancelTimer) {
            cancelSleepTimer()
        }

        _mediaPlayersMap.values.forEach { buttonData ->
            val resourceId = buttonData.rawResourceId
            nextGeneration(resourceId)
            releasePlayer(resourceId)
            buttonData.isPlaying.value = false
            buttonData.lastPosition = 0
        }

        if (stopService) {
            ForegroundService.stop(appContext)
        }
    }

    /**
     * Resumes previously selected sounds. Returns true if at least one sound was started.
     */
    fun resumePlayers(context: Context, syncService: Boolean = true): Boolean {
        val appContext = context.applicationContext
        val soundPreferences = SoundPreferences(appContext)
        val playingSoundKeys = soundPreferences.getPlayingSounds()
        if (playingSoundKeys.isEmpty()) {
            return false
        }
        playingSoundKeys.forEach { soundKey ->
            getButtonDataByFileName(soundKey)?.let { buttonData ->
                prepareAndStartMediaPlayer(buttonData, appContext, syncService = false)
            }
        }
        val started = isAnySoundPlaying()
        if (syncService && started) {
            ForegroundService.sync(appContext)
        }
        return started
    }

    fun prepareAndStartMediaPlayer(
        buttonData: ButtonData,
        context: Context,
        syncService: Boolean = true
    ) {
        val appContext = context.applicationContext
        val resourceId = buttonData.rawResourceId
        val generation = nextGeneration(resourceId)
        releasePlayer(resourceId)

        var mediaPlayer: MediaPlayer? = null
        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(audioAttributes)
                isLooping = true
                setVolume(buttonData.volume, buttonData.volume)
                setOnPreparedListener { preparedPlayer ->
                    if (prepareGenerations[resourceId] != generation) {
                        runCatching { preparedPlayer.release() }
                            .onFailure { e -> Timber.w(e, "Ignoring stale MediaPlayer release error") }
                        return@setOnPreparedListener
                    }
                    runCatching {
                        preparedPlayer.setVolume(buttonData.volume, buttonData.volume)
                        if (buttonData.lastPosition > 0) {
                            preparedPlayer.seekTo(buttonData.lastPosition)
                        }
                        preparedPlayer.start()
                    }.onFailure { e ->
                        Timber.e(e, "Error starting MediaPlayer for: ${buttonData.fileName}")
                        releasePlayer(resourceId)
                        buttonData.isPlaying.value = false
                        SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingKeys())
                        ForegroundService.sync(appContext)
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Timber.e("MediaPlayer error for ${buttonData.fileName}: what=$what, extra=$extra")
                    if (prepareGenerations[resourceId] == generation) {
                        releasePlayer(resourceId)
                        buttonData.isPlaying.value = false
                        SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingKeys())
                        ForegroundService.sync(appContext)
                    }
                    true
                }
            }

            appContext.resources.openRawResourceFd(resourceId).use { afd ->
                mediaPlayer.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }

            activePlayers[resourceId] = mediaPlayer
            buttonData.isPlaying.value = true
            SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingKeys())
            mediaPlayer.prepareAsync()

            if (syncService) {
                ForegroundService.sync(appContext)
            }
        } catch (e: Exception) {
            Timber.e(e, "Error preparing MediaPlayer for: ${buttonData.fileName}")
            if (mediaPlayer != null) {
                runCatching { mediaPlayer.release() }
                    .onFailure { releaseError -> Timber.w(releaseError, "Ignoring failed MediaPlayer release error") }
            }
            activePlayers.remove(resourceId)
            buttonData.isPlaying.value = false
            SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingKeys())
            if (syncService) {
                ForegroundService.sync(appContext)
            }
        }
    }

    fun startSleepTimer(minutes: Int, context: Context) {
        if (minutes <= 0) return
        val appContext = context.applicationContext
        val durationMs = SleepTimerUtils.minutesToDurationMs(minutes)
        val endTimeElapsedMs = SystemClock.elapsedRealtime() + durationMs

        timerJob?.cancel()
        _remainingTimeSeconds.value = SleepTimerUtils.computeRemainingSeconds(
            endTimeElapsedMs = endTimeElapsedMs,
            nowElapsedMs = SystemClock.elapsedRealtime()
        )

        timerJob = scope.launch {
            while (true) {
                val remaining = SleepTimerUtils.computeRemainingSeconds(
                    endTimeElapsedMs = endTimeElapsedMs,
                    nowElapsedMs = SystemClock.elapsedRealtime()
                )
                if (remaining <= 0) {
                    break
                }
                _remainingTimeSeconds.value = remaining
                delay(500L)
            }
            _remainingTimeSeconds.value = null
            timerJob = null
            stopAllPlayers(appContext, cancelTimer = false)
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
            localizedContext.getString(R.string.notification_channel_timer),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            enableVibration(false)
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(localizedContext, TIMER_CHANNEL_ID)
            .setContentTitle(localizedContext.getString(R.string.app_name))
            .setContentText(localizedContext.getString(R.string.sleep_timer_ended))
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setSound(null)
            .setVibrate(null)
            .build()

        runCatching {
            notificationManager.notify(TIMER_NOTIFICATION_ID, notification)
        }.onFailure { e ->
            Timber.w(e, "Failed to post timer-end notification")
        }
    }
}
