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
import androidx.compose.runtime.mutableFloatStateOf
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
import java.io.File

object SoundManager {
    private const val TIMER_NOTIFICATION_ID = 2
    private const val TIMER_CHANNEL_ID = "timer_channel"
    private const val DUCK_VOLUME_FACTOR = 0.25f
    private const val FADE_IN_DURATION_MS = 1000L
    private const val FADE_STEP_MS = 50L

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

    private val _mediaPlayersMap = mutableStateMapOf<String, ButtonData>()
    val mediaPlayersMap: Map<String, ButtonData> get() = _mediaPlayersMap

    private val activePlayers = mutableMapOf<String, ExoPlayer>()
    private val fadeInJobs = mutableMapOf<String, Job>()

    private val _remainingTimeSeconds = mutableStateOf<Int?>(null)
    val remainingTimeSeconds: State<Int?> get() = _remainingTimeSeconds

    private val _masterVolume = mutableFloatStateOf(1.0f)
    val masterVolume: State<Float> get() = _masterVolume

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private var timerEndElapsedMs: Long = 0L
    private var isInitialized = false

    private var appContextRef: Context? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private var isDucked = false
    private var timerFadeMultiplier = 1f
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
                        getButtonDataByKey(key)?.let { buttonData ->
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
        val appContext = context.applicationContext
        appContextRef = appContext
        if (isInitialized) {
            refreshLabels(context)
            return
        }
        Timber.d("Initializing SoundManager catalog (lazy ExoPlayer creation)")
        val prefs = SoundPreferences(appContext)
        val savedVolumes = prefs.getSoundVolumes()
        val favorites = prefs.getFavorites()
        _masterVolume.floatValue = prefs.getMasterVolume()

        soundCatalog.forEach { entry ->
            val label = context.getString(entry.labelResId)
            val key = entry.fileName
            _mediaPlayersMap[key] = ButtonData(
                key = key,
                rawResourceId = entry.rawResourceId,
                fileName = entry.fileName,
                label = label,
                volume = savedVolumes[key] ?: 1.0f,
                isFavorite = mutableStateOf(key in favorites),
                isCustom = false
            )
        }

        val customRepo = CustomSoundRepository(appContext)
        customRepo.getAll().forEach { entry ->
            _mediaPlayersMap[entry.id] = ButtonData(
                key = entry.id,
                fileName = entry.id,
                label = entry.displayName,
                volume = savedVolumes[entry.id] ?: 1.0f,
                isFavorite = mutableStateOf(entry.id in favorites),
                isCustom = true,
                customFilePath = customRepo.getFile(entry).absolutePath
            )
        }

        isInitialized = true
    }

    fun refreshLabels(context: Context) {
        var changed = false
        _mediaPlayersMap.entries.toList().forEach { (key, buttonData) ->
            if (buttonData.isCustom) return@forEach
            val updatedLabel = resolveLabel(context, buttonData.fileName)
            if (buttonData.label != updatedLabel) {
                _mediaPlayersMap[key] = buttonData.copy(label = updatedLabel)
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

    fun getButtonDataByKey(key: String): ButtonData? = _mediaPlayersMap[key]

    fun isAnySoundPlaying(): Boolean = _mediaPlayersMap.values.any { it.isPlaying.value }

    fun getActiveSounds(): List<ButtonData> =
        _mediaPlayersMap.values.filter { it.isPlaying.value }.sortedBy { it.label }

    fun getFavoriteSounds(): List<ButtonData> =
        _mediaPlayersMap.values.filter { it.isFavorite.value }.sortedBy { it.label }

    private fun getCurrentlyPlayingKeys(): Set<String> =
        _mediaPlayersMap.values
            .filter { it.isPlaying.value }
            .map { it.key }
            .toSet()

    /**
     * Returns localized names of the currently playing sounds, or previously saved sounds if paused.
     */
    fun getDisplaySoundLabels(context: Context): List<String> {
        val localizedContext = LanguageManager.applyLocale(context)
        val active = _mediaPlayersMap.values
            .filter { it.isPlaying.value }
            .map { if (it.isCustom) it.label else resolveLabel(localizedContext, it.fileName) }
        if (active.isNotEmpty()) {
            return active
        }
        val savedKeys = SoundPreferences(localizedContext.applicationContext).getPlayingSounds()
        return buildList {
            soundCatalog
                .filter { it.fileName in savedKeys }
                .forEach { add(localizedContext.getString(it.labelResId)) }
            _mediaPlayersMap.values
                .filter { it.isCustom && it.key in savedKeys }
                .forEach { add(it.label) }
        }
    }

    fun toggleFavorite(buttonData: ButtonData, context: Context) {
        val appContext = context.applicationContext
        val newValue = !buttonData.isFavorite.value
        buttonData.isFavorite.value = newValue
        val favorites = _mediaPlayersMap.values
            .filter { it.isFavorite.value }
            .map { it.key }
            .toSet()
        SoundPreferences(appContext).saveFavorites(favorites)
    }

    fun playFavorites(context: Context): Boolean {
        val appContext = context.applicationContext
        val favorites = getFavoriteSounds()
        if (favorites.isEmpty()) return false
        if (!requestAudioFocus(appContext)) return false
        transientlyPausedKeys = emptySet()

        val favoriteKeys = favorites.map { it.key }.toSet()
        // Pause non-favorite currently playing sounds so Play Favorites switches cleanly
        _mediaPlayersMap.values
            .filter { it.isPlaying.value && it.key !in favoriteKeys }
            .forEach { nonFav ->
                releasePlayer(nonFav.key)
                nonFav.isPlaying.value = false
            }

        favorites.forEach { buttonData ->
            if (!buttonData.isPlaying.value) {
                prepareAndStartMediaPlayer(buttonData, appContext, syncService = false)
            }
        }
        val started = isAnySoundPlaying()
        if (started) {
            ForegroundService.sync(appContext)
        } else {
            abandonAudioFocus(appContext)
        }
        return started
    }

    fun importCustomSound(uri: Uri, context: Context): Result<ButtonData> {
        val appContext = context.applicationContext
        val repo = CustomSoundRepository(appContext)
        return repo.importFromUri(uri).map { entry ->
            val buttonData = ButtonData(
                key = entry.id,
                fileName = entry.id,
                label = entry.displayName,
                volume = 1.0f,
                isFavorite = mutableStateOf(false),
                isCustom = true,
                customFilePath = repo.getFile(entry).absolutePath
            )
            _mediaPlayersMap[entry.id] = buttonData
            buttonData
        }
    }

    fun renameCustomSound(key: String, newName: String, context: Context): Boolean {
        val appContext = context.applicationContext
        val existing = _mediaPlayersMap[key] ?: return false
        if (!existing.isCustom) return false
        val trimmed = newName.trim().take(60)
        if (trimmed.isBlank()) return false
        val updated = CustomSoundRepository(appContext).rename(key, trimmed)
        if (updated) {
            _mediaPlayersMap[key] = existing.copy(label = trimmed)
            if (existing.isPlaying.value) {
                ForegroundService.refreshNotification(appContext)
            }
        }
        return updated
    }

    fun deleteCustomSound(key: String, context: Context): Boolean {
        val appContext = context.applicationContext
        val existing = _mediaPlayersMap[key] ?: return false
        if (!existing.isCustom) return false
        releasePlayer(key)
        _mediaPlayersMap.remove(key)
        val deleted = CustomSoundRepository(appContext).delete(key)

        val prefs = SoundPreferences(appContext)
        prefs.savePlayingSounds(prefs.getPlayingSounds() - key)
        prefs.saveFavorites(prefs.getFavorites() - key)
        val volumes = prefs.getSoundVolumes() - key
        prefs.saveSoundVolumes(volumes)

        if (existing.isPlaying.value) {
            if (!isAnySoundPlaying()) {
                abandonAudioFocus(appContext)
            }
            ForegroundService.sync(appContext)
        }
        return deleted
    }

    private fun effectiveVolume(baseVolume: Float, fadeInMultiplier: Float = 1f): Float {
        val duckFactor = if (isDucked) DUCK_VOLUME_FACTOR else 1f
        return (baseVolume * _masterVolume.floatValue * timerFadeMultiplier * fadeInMultiplier * duckFactor)
            .coerceIn(0f, 1f)
    }

    private fun applyAllVolumes() {
        _mediaPlayersMap.values.forEach { buttonData ->
            activePlayers[buttonData.key]?.volume = effectiveVolume(buttonData.volume)
        }
    }

    fun setMasterVolume(volume: Float, context: Context? = null) {
        val clamped = volume.coerceIn(0f, 1f)
        _masterVolume.floatValue = clamped
        applyAllVolumes()
        (context?.applicationContext ?: appContextRef)?.let { ctx ->
            SoundPreferences(ctx).setMasterVolume(clamped)
        }
    }

    fun setVolume(buttonData: ButtonData, volume: Float, persist: Boolean = false) {
        val clamped = volume.coerceIn(0f, 1f)
        buttonData.volume = clamped
        fadeInJobs.remove(buttonData.key)?.cancel()
        activePlayers[buttonData.key]?.volume = effectiveVolume(clamped)
        if (persist) {
            persistSoundVolumes()
        }
    }

    fun persistSoundVolumes() {
        val ctx = appContextRef ?: return
        val volumes = _mediaPlayersMap.values
            .filter { it.volume < 0.999f || it.volume != 1.0f }
            .associate { it.key to it.volume }
        SoundPreferences(ctx).saveSoundVolumes(volumes)
    }

    fun resetAllVolumes(context: Context) {
        val appContext = context.applicationContext
        _mediaPlayersMap.values.forEach { buttonData ->
            buttonData.volume = 1.0f
        }
        _masterVolume.floatValue = 1.0f
        applyAllVolumes()
        val prefs = SoundPreferences(appContext)
        prefs.resetSoundVolumes()
        prefs.setMasterVolume(1.0f)
    }

    fun onMixWithOtherAppsChanged(mixEnabled: Boolean, context: Context) {
        val appContext = context.applicationContext
        if (mixEnabled) {
            abandonAudioFocus(appContext)
        } else if (isAnySoundPlaying()) {
            requestAudioFocus(appContext)
        }
    }

    private fun requestAudioFocus(context: Context): Boolean {
        val prefs = SoundPreferences(context.applicationContext)
        if (prefs.getMixWithOtherApps()) {
            return true
        }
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

    private fun releasePlayer(key: String) {
        fadeInJobs.remove(key)?.cancel()
        val player = activePlayers.remove(key) ?: return
        runCatching {
            player.release()
        }.onFailure { e ->
            Timber.w(e, "Ignoring ExoPlayer release error for key=$key")
        }
    }

    fun pauseSound(buttonData: ButtonData, context: Context) {
        val appContext = context.applicationContext
        val key = buttonData.key
        activePlayers[key]?.let { player ->
            buttonData.lastPosition = player.currentPosition.coerceAtLeast(0L).toInt()
        }
        releasePlayer(key)
        buttonData.isPlaying.value = false
        val activeKeys = getCurrentlyPlayingKeys()
        SoundPreferences(appContext).savePlayingSounds(activeKeys)
        if (activeKeys.isEmpty()) {
            transientlyPausedKeys = emptySet()
            timerFadeMultiplier = 1f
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
            activePlayers[buttonData.key]?.let { player ->
                buttonData.lastPosition = player.currentPosition.coerceAtLeast(0L).toInt()
            }
            releasePlayer(buttonData.key)
            buttonData.isPlaying.value = false
        }
        timerFadeMultiplier = 1f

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
            SoundPreferences(appContext).savePlayingSounds(currentlyPlayingKeys)
        }

        if (cancelTimer) {
            cancelSleepTimer(notifyService = false)
        }

        transientlyPausedKeys = emptySet()
        timerFadeMultiplier = 1f
        _mediaPlayersMap.values.forEach { buttonData ->
            releasePlayer(buttonData.key)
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
            getButtonDataByKey(soundKey)?.let { buttonData ->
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
        val key = buttonData.key

        if (!requestAudioFocus(appContext)) {
            return
        }

        transientlyPausedKeys = emptySet()
        releasePlayer(key)

        try {
            val mediaUri = if (buttonData.isCustom && buttonData.customFilePath != null) {
                Uri.fromFile(File(buttonData.customFilePath))
            } else {
                Uri.Builder()
                    .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
                    .authority(appContext.packageName)
                    .appendPath(buttonData.rawResourceId.toString())
                    .build()
            }

            val shouldFadeIn = SoundPreferences(appContext).getFadeDurationSeconds() > 0

            val player = ExoPlayer.Builder(appContext)
                .build()
                .apply {
                    setAudioAttributes(exoAudioAttributes, /* handleAudioFocus = */ false)
                    setWakeMode(C.WAKE_MODE_LOCAL)
                    trackSelectionParameters = trackSelectionParameters
                        .buildUpon()
                        .setAudioOffloadPreferences(
                            AudioOffloadPreferences.Builder()
                                .setAudioOffloadMode(AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                                .build()
                        )
                        .build()
                    repeatMode = Player.REPEAT_MODE_ONE
                    volume = if (shouldFadeIn) 0f else effectiveVolume(buttonData.volume)
                    addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            Timber.e(error, "ExoPlayer error for: ${buttonData.fileName}")
                            releasePlayer(key)
                            buttonData.isPlaying.value = false
                            val activeKeys = getCurrentlyPlayingKeys()
                            SoundPreferences(appContext).savePlayingSounds(activeKeys)
                            if (activeKeys.isEmpty()) {
                                abandonAudioFocus(appContext)
                            }
                            ForegroundService.sync(appContext)
                        }
                    })
                    setMediaItem(MediaItem.fromUri(mediaUri))
                    if (buttonData.lastPosition > 0) {
                        seekTo(buttonData.lastPosition.toLong())
                    }
                    playWhenReady = true
                    prepare()
                }

            activePlayers[key] = player
            buttonData.isPlaying.value = true
            SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingKeys())

            if (shouldFadeIn) {
                fadeInJobs[key] = scope.launch {
                    val startMs = SystemClock.elapsedRealtime()
                    while (true) {
                        val elapsed = SystemClock.elapsedRealtime() - startMs
                        val progress = (elapsed.toFloat() / FADE_IN_DURATION_MS).coerceIn(0f, 1f)
                        activePlayers[key]?.volume = effectiveVolume(buttonData.volume, progress)
                        if (progress >= 1f) break
                        delay(FADE_STEP_MS)
                    }
                    fadeInJobs.remove(key)
                }
            }

            if (syncService) {
                ForegroundService.sync(appContext)
            }
        } catch (e: Exception) {
            Timber.e(e, "Error starting ExoPlayer for: ${buttonData.fileName}")
            releasePlayer(key)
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

    fun addSleepTimerMinutes(extraMinutes: Int, context: Context) {
        val appContext = context.applicationContext
        val now = SystemClock.elapsedRealtime()
        if (timerJob != null && timerEndElapsedMs > now) {
            val remainingMinutes = ((timerEndElapsedMs - now) / 60_000L).toInt()
            val newTotalMinutes = (remainingMinutes + extraMinutes)
                .coerceIn(SleepTimerUtils.MIN_MINUTES, SleepTimerUtils.MAX_MINUTES)
            startSleepTimer(newTotalMinutes, appContext)
        } else {
            startSleepTimer(extraMinutes, appContext)
        }
    }

    fun startSleepTimer(minutes: Int, context: Context) {
        if (minutes <= 0) return
        val appContext = context.applicationContext
        val durationMs = SleepTimerUtils.minutesToDurationMs(minutes)
        timerEndElapsedMs = SystemClock.elapsedRealtime() + durationMs
        timerFadeMultiplier = 1f
        applyAllVolumes()

        timerJob?.cancel()
        val initialRemaining = SleepTimerUtils.computeRemainingSeconds(
            endTimeElapsedMs = timerEndElapsedMs,
            nowElapsedMs = SystemClock.elapsedRealtime()
        )
        _remainingTimeSeconds.value = initialRemaining
        if (isAnySoundPlaying()) {
            ForegroundService.refreshNotification(appContext)
        }

        timerJob = scope.launch {
            var lastNotifiedMinute = (initialRemaining + 59) / 60
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val remainingMs = timerEndElapsedMs - now
                val remaining = SleepTimerUtils.computeRemainingSeconds(timerEndElapsedMs, now)
                if (remaining <= 0) {
                    break
                }
                _remainingTimeSeconds.value = remaining

                val fadeDurationMs = SoundPreferences(appContext).getFadeDurationSeconds() * 1000L
                val newFade = SleepTimerUtils.computeFadeMultiplier(remainingMs, fadeDurationMs)
                if (newFade != timerFadeMultiplier) {
                    timerFadeMultiplier = newFade
                    applyAllVolumes()
                }

                val currentMinute = (remaining + 59) / 60
                if (currentMinute != lastNotifiedMinute) {
                    lastNotifiedMinute = currentMinute
                    if (isAnySoundPlaying()) {
                        ForegroundService.refreshNotification(appContext)
                    }
                }
                delay(if (remainingMs <= fadeDurationMs) 150L else 500L)
            }
            _remainingTimeSeconds.value = null
            timerJob = null
            timerFadeMultiplier = 1f
            stopAllPlayers(appContext, cancelTimer = false)
            showTimerEndNotification(appContext)
        }
    }

    fun cancelSleepTimer(notifyService: Boolean = true) {
        val wasRunning = timerJob != null || _remainingTimeSeconds.value != null
        timerJob?.cancel()
        timerJob = null
        timerEndElapsedMs = 0L
        timerFadeMultiplier = 1f
        _remainingTimeSeconds.value = null
        applyAllVolumes()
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
