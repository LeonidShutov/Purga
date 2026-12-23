package com.leonidshutov.purga

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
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
    private const val DUCK_VOLUME_FACTOR = 0.25f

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

    private val exoAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
    }

    private val platformAudioAttributes: PlatformAudioAttributes by lazy {
        PlatformAudioAttributes.Builder()
            .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }

    private val _mediaPlayersMap = mutableStateMapOf<Int, ButtonData>()
    val mediaPlayersMap: Map<Int, ButtonData> get() = _mediaPlayersMap

    private val activePlayers = mutableMapOf<Int, ExoPlayer>()

    private val _remainingTimeSeconds = mutableStateOf<Int?>(null)
    val remainingTimeSeconds: State<Int?> get() = _remainingTimeSeconds

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private var isInitialized = false

    private var appContextRef: Context? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private var isDucked = false
    private var transientlyPausedKeys: Set<String> = emptySet()

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val ctx = appContextRef ?: return@OnAudioFocusChangeListener
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                if (isDucked) {
                    isDucked = false
                    applyAllVolumes()
                }
                if (transientlyPausedKeys.isNotEmpty()) {
                    val keysToResume = transientlyPausedKeys
                    transientlyPausedKeys = emptySet()
                    keysToResume.forEach { key ->
                        getButtonDataByFileName(key)?.let { buttonData ->
                            prepareAndStartMediaPlayer(buttonData, ctx, syncService = false)
                        }
                    }
                    if (isAnySoundPlaying()) {
                        ForegroundService.sync(ctx)
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                isDucked = true
                applyAllVolumes()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val activeKeys = getCurrentlyPlayingKeys()
                if (activeKeys.isNotEmpty()) {
                    transientlyPausedKeys = activeKeys
                    pauseAllPlayers(ctx, keepPausedNotification = true, abandonFocus = false)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                transientlyPausedKeys = emptySet()
                hasAudioFocus = false
                isDucked = false
                if (isAnySoundPlaying()) {
                    pauseAllPlayers(ctx, keepPausedNotification = true, abandonFocus = true)
                }
            }
        }
    }

    fun initialize(context: Context) {
        appContextRef = context.applicationContext
        if (isInitialized) {
            refreshLabels(context)
            return
        }
        Timber.d("Initializing SoundManager catalog (lazy ExoPlayer creation)")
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

    fun getButtonDataByFileName(fileName: String): ButtonData? =
        _mediaPlayersMap.values.firstOrNull { it.fileName == fileName }

    fun isAnySoundPlaying(): Boolean = _mediaPlayersMap.values.any { it.isPlaying.value }

    private fun getCurrentlyPlayingKeys(): Set<String> =
        _mediaPlayersMap.values
            .filter { it.isPlaying.value }
            .map { it.fileName }
            .toSet()

    fun getActiveSoundCount(): Int = _mediaPlayersMap.values.count { it.isPlaying.value }

    /**
     * Returns localized names of the currently playing sounds, or previously saved sounds if paused.
     */
    fun getDisplaySoundLabels(context: Context): List<String> {
        val localizedContext = LanguageManager.applyLocale(context)
        val active = _mediaPlayersMap.values
            .filter { it.isPlaying.value }
            .map { resolveLabel(localizedContext, it.fileName) }
        if (active.isNotEmpty()) {
            return active
        }
        val savedKeys = SoundPreferences(localizedContext.applicationContext).getPlayingSounds()
        return soundCatalog
            .filter { it.fileName in savedKeys }
            .map { localizedContext.getString(it.labelResId) }
    }

    private fun effectiveVolume(baseVolume: Float): Float =
        if (isDucked) (baseVolume * DUCK_VOLUME_FACTOR).coerceIn(0f, 1f) else baseVolume.coerceIn(0f, 1f)

    private fun applyAllVolumes() {
        _mediaPlayersMap.values.forEach { buttonData ->
            activePlayers[buttonData.rawResourceId]?.volume = effectiveVolume(buttonData.volume)
        }
    }

    fun setVolume(buttonData: ButtonData, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        buttonData.volume = clamped
        activePlayers[buttonData.rawResourceId]?.volume = effectiveVolume(clamped)
    }

    private fun requestAudioFocus(context: Context): Boolean {
        if (hasAudioFocus) return true
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val request = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(platformAudioAttributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(audioFocusChangeListener)
            .build()
            .also { audioFocusRequest = it }

        val result = audioManager.requestAudioFocus(request)
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!hasAudioFocus) {
            Timber.w("Audio focus request denied (result=$result)")
        }
        return hasAudioFocus
    }

    private fun abandonAudioFocus(context: Context) {
        val request = audioFocusRequest ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.abandonAudioFocusRequest(request)
        hasAudioFocus = false
        isDucked = false
    }

    private fun releasePlayer(resourceId: Int) {
        val player = activePlayers.remove(resourceId) ?: return
        runCatching {
            player.release()
        }.onFailure { e ->
            Timber.w(e, "Ignoring ExoPlayer release error for resourceId=$resourceId")
        }
    }

    fun pauseSound(buttonData: ButtonData, context: Context) {
        val appContext = context.applicationContext
        val resourceId = buttonData.rawResourceId
        activePlayers[resourceId]?.let { player ->
            buttonData.lastPosition = player.currentPosition.coerceAtLeast(0L).toInt()
        }
        releasePlayer(resourceId)
        buttonData.isPlaying.value = false
        val activeKeys = getCurrentlyPlayingKeys()
        SoundPreferences(appContext).savePlayingSounds(activeKeys)
        if (activeKeys.isEmpty()) {
            transientlyPausedKeys = emptySet()
            abandonAudioFocus(appContext)
        }
        ForegroundService.sync(appContext)
    }

    /**
     * Pauses all currently playing sounds while keeping their last positions and saved selection
     * so Play can resume smoothly.
     */
    fun pauseAllPlayers(
        context: Context,
        keepPausedNotification: Boolean = true,
        abandonFocus: Boolean = true
    ) {
        val appContext = context.applicationContext
        val currentlyPlayingKeys = getCurrentlyPlayingKeys()
        if (currentlyPlayingKeys.isNotEmpty()) {
            SoundPreferences(appContext).savePlayingSounds(currentlyPlayingKeys)
        }

        _mediaPlayersMap.values.forEach { buttonData ->
            val resourceId = buttonData.rawResourceId
            activePlayers[resourceId]?.let { player ->
                buttonData.lastPosition = player.currentPosition.coerceAtLeast(0L).toInt()
            }
            releasePlayer(resourceId)
            buttonData.isPlaying.value = false
        }

        if (abandonFocus) {
            transientlyPausedKeys = emptySet()
            abandonAudioFocus(appContext)
        }

        if (keepPausedNotification) {
            ForegroundService.showPausedNotification(appContext)
        } else {
            ForegroundService.stop(appContext)
        }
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
            cancelSleepTimer(notifyService = false)
        }

        transientlyPausedKeys = emptySet()
        _mediaPlayersMap.values.forEach { buttonData ->
            releasePlayer(buttonData.rawResourceId)
            buttonData.isPlaying.value = false
            buttonData.lastPosition = 0
        }

        abandonAudioFocus(appContext)

        if (stopService) {
            ForegroundService.stop(appContext)
        }
    }

    /**
     * Resumes previously selected sounds. Returns true if at least one sound was started.
     */
    fun resumePlayers(context: Context, syncService: Boolean = true): Boolean {
        val appContext = context.applicationContext
        appContextRef = appContext
        val soundPreferences = SoundPreferences(appContext)
        val playingSoundKeys = soundPreferences.getPlayingSounds()
        if (playingSoundKeys.isEmpty()) {
            return false
        }
        if (!requestAudioFocus(appContext)) {
            return false
        }
        transientlyPausedKeys = emptySet()
        playingSoundKeys.forEach { soundKey ->
            getButtonDataByFileName(soundKey)?.let { buttonData ->
                prepareAndStartMediaPlayer(buttonData, appContext, syncService = false)
            }
        }
        val started = isAnySoundPlaying()
        if (!started) {
            abandonAudioFocus(appContext)
        } else if (syncService) {
            ForegroundService.sync(appContext)
        }
        return started
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun prepareAndStartMediaPlayer(
        buttonData: ButtonData,
        context: Context,
        syncService: Boolean = true
    ) {
        val appContext = context.applicationContext
        appContextRef = appContext
        val resourceId = buttonData.rawResourceId

        if (!requestAudioFocus(appContext)) {
            return
        }

        transientlyPausedKeys = emptySet()
        releasePlayer(resourceId)

        try {
            val rawUri = Uri.Builder()
                .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
                .authority(appContext.packageName)
                .appendPath(resourceId.toString())
                .build()

            val player = ExoPlayer.Builder(appContext)
                .build()
                .apply {
                    // Do not let individual players steal audio focus from one another;
                    // SoundManager manages a single AudioFocusRequest for the whole mix.
                    setAudioAttributes(exoAudioAttributes, /* handleAudioFocus = */ false)
                    setWakeMode(C.WAKE_MODE_LOCAL)
                    // Disable compressed offload so adding a second sound mixes cleanly in PCM
                    // without tearing down the first sound's DSP offload track.
                    trackSelectionParameters = trackSelectionParameters
                        .buildUpon()
                        .setAudioOffloadPreferences(
                            AudioOffloadPreferences.Builder()
                                .setAudioOffloadMode(AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                                .build()
                        )
                        .build()
                    repeatMode = Player.REPEAT_MODE_ONE
                    volume = effectiveVolume(buttonData.volume)
                    addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            Timber.e(error, "ExoPlayer error for: ${buttonData.fileName}")
                            releasePlayer(resourceId)
                            buttonData.isPlaying.value = false
                            val activeKeys = getCurrentlyPlayingKeys()
                            SoundPreferences(appContext).savePlayingSounds(activeKeys)
                            if (activeKeys.isEmpty()) {
                                abandonAudioFocus(appContext)
                            }
                            ForegroundService.sync(appContext)
                        }
                    })
                    setMediaItem(MediaItem.fromUri(rawUri))
                    if (buttonData.lastPosition > 0) {
                        seekTo(buttonData.lastPosition.toLong())
                    }
                    playWhenReady = true
                    prepare()
                }

            activePlayers[resourceId] = player
            buttonData.isPlaying.value = true
            SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingKeys())

            if (syncService) {
                ForegroundService.sync(appContext)
            }
        } catch (e: Exception) {
            Timber.e(e, "Error starting ExoPlayer for: ${buttonData.fileName}")
            releasePlayer(resourceId)
            buttonData.isPlaying.value = false
            val activeKeys = getCurrentlyPlayingKeys()
            SoundPreferences(appContext).savePlayingSounds(activeKeys)
            if (activeKeys.isEmpty()) {
                abandonAudioFocus(appContext)
            }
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
        val initialRemaining = SleepTimerUtils.computeRemainingSeconds(
            endTimeElapsedMs = endTimeElapsedMs,
            nowElapsedMs = SystemClock.elapsedRealtime()
        )
        _remainingTimeSeconds.value = initialRemaining
        if (isAnySoundPlaying()) {
            ForegroundService.refreshNotification(appContext)
        }

        timerJob = scope.launch {
            var lastNotifiedMinute = (initialRemaining + 59) / 60
            while (true) {
                val remaining = SleepTimerUtils.computeRemainingSeconds(
                    endTimeElapsedMs = endTimeElapsedMs,
                    nowElapsedMs = SystemClock.elapsedRealtime()
                )
                if (remaining <= 0) {
                    break
                }
                _remainingTimeSeconds.value = remaining
                val currentMinute = (remaining + 59) / 60
                if (currentMinute != lastNotifiedMinute) {
                    lastNotifiedMinute = currentMinute
                    if (isAnySoundPlaying()) {
                        ForegroundService.refreshNotification(appContext)
                    }
                }
                delay(500L)
            }
            _remainingTimeSeconds.value = null
            timerJob = null
            stopAllPlayers(appContext, cancelTimer = false)
            showTimerEndNotification(appContext)
        }
    }

    fun cancelSleepTimer(notifyService: Boolean = true) {
        val wasRunning = timerJob != null || _remainingTimeSeconds.value != null
        timerJob?.cancel()
        timerJob = null
        _remainingTimeSeconds.value = null
        val ctx = appContextRef
        if (notifyService && wasRunning && ctx != null && isAnySoundPlaying()) {
            ForegroundService.refreshNotification(ctx)
        }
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
            setShowBadge(false)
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
