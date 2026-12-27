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
import androidx.annotation.OptIn as AndroidXOptIn
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import java.util.UUID
import kotlin.random.Random

@AndroidXOptIn(UnstableApi::class)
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
        SoundEntry(R.raw.ambience_cafe, "ambience_cafe", R.string.sound_ambience_cafe),
        SoundEntry(R.raw.ambience_catpurr, "ambience_catpurr", R.string.sound_ambience_catpurr),
        SoundEntry(R.raw.ambience_fireplace, "ambience_fireplace", R.string.sound_ambience_fireplace),
        SoundEntry(R.raw.ambience_train, "ambience_train", R.string.sound_ambience_train),
        SoundEntry(R.raw.ambience_windchimes, "ambience_windchimes", R.string.sound_ambience_windchimes),
        SoundEntry(R.raw.animals_cicadas, "animals_cicadas", R.string.sound_animals_cicadas),
        SoundEntry(R.raw.animals_crickets, "animals_crickets", R.string.sound_animals_crickets),
        SoundEntry(R.raw.animals_frogs, "animals_frogs", R.string.sound_animals_frogs),
        SoundEntry(R.raw.animals_humpbackwhale, "animals_humpbackwhale", R.string.sound_animals_humpbackwhale),
        SoundEntry(R.raw.animals_humpbackwhale2, "animals_humpbackwhale2", R.string.sound_animals_humpbackwhale2),
        SoundEntry(R.raw.birds, "birds", R.string.sound_birds),
        SoundEntry(R.raw.birds2, "birds2", R.string.sound_birds2),
        SoundEntry(R.raw.birds3, "birds3", R.string.sound_birds3),
        SoundEntry(R.raw.birds_dawn, "birds_dawn", R.string.sound_birds_dawn),
        SoundEntry(R.raw.birds_evening, "birds_evening", R.string.sound_birds_evening),
        SoundEntry(R.raw.birds_owl, "birds_owl", R.string.sound_birds_owl),
        SoundEntry(R.raw.birds_parrots, "birds_parrots", R.string.sound_birds_parrots),
        SoundEntry(R.raw.birds_seagulls, "birds_seagulls", R.string.sound_birds_seagulls),
        SoundEntry(R.raw.birds_snowgoose, "birds_snowgoose", R.string.sound_birds_snowgoose),
        SoundEntry(R.raw.forest_bonfire, "forest_bonfire", R.string.sound_forest_bonfire),
        SoundEntry(R.raw.forest_edge, "forest_edge", R.string.sound_forest_edge),
        SoundEntry(R.raw.forest_night, "forest_night", R.string.sound_forest_night),
        SoundEntry(R.raw.forest_rainforest, "forest_rainforest", R.string.sound_forest_rainforest),
        SoundEntry(R.raw.forest_windtrees, "forest_windtrees", R.string.sound_forest_windtrees),
        SoundEntry(R.raw.noise_ac, "noise_ac", R.string.sound_noise_ac),
        SoundEntry(R.raw.noise_fan, "noise_fan", R.string.sound_noise_fan),
        SoundEntry(R.raw.noise_pink, "noise_pink", R.string.sound_noise_pink),
        SoundEntry(R.raw.noise_white, "noise_white", R.string.sound_noise_white),
        SoundEntry(R.raw.rain_puddle, "rain_puddle", R.string.sound_rain_puddle),
        SoundEntry(R.raw.rain_roof, "rain_roof", R.string.sound_rain_roof),
        SoundEntry(R.raw.rain_summer, "rain_summer", R.string.sound_rain_summer),
        SoundEntry(R.raw.rain_tent, "rain_tent", R.string.sound_rain_tent),
        SoundEntry(R.raw.rain_windshield, "rain_windshield", R.string.sound_rain_windshield),
        SoundEntry(R.raw.water_beach, "water_beach", R.string.sound_water_beach),
        SoundEntry(R.raw.water_foreststream, "water_foreststream", R.string.sound_water_foreststream),
        SoundEntry(R.raw.water_marsh, "water_marsh", R.string.sound_water_marsh),
        SoundEntry(R.raw.water_mountainstream, "water_mountainstream", R.string.sound_water_mountainstream),
        SoundEntry(R.raw.water_oceanwaves, "water_oceanwaves", R.string.sound_water_oceanwaves),
        SoundEntry(R.raw.water_riverside, "water_riverside", R.string.sound_water_riverside),
        SoundEntry(R.raw.water_seacliffs, "water_seacliffs", R.string.sound_water_seacliffs),
        SoundEntry(R.raw.weather_blizzard, "weather_blizzard", R.string.sound_weather_blizzard),
        SoundEntry(R.raw.weather_blizzard2, "weather_blizzard2", R.string.sound_weather_blizzard2),
        SoundEntry(R.raw.weather_hail, "weather_hail", R.string.sound_weather_hail),
        SoundEntry(R.raw.weather_lakesounds, "weather_lakesounds", R.string.sound_weather_lakesounds),
        SoundEntry(R.raw.weather_storm, "weather_storm", R.string.sound_weather_storm),
        SoundEntry(R.raw.weather_thunder, "weather_thunder", R.string.sound_weather_thunder),
        SoundEntry(R.raw.weather_windinside, "weather_windinside", R.string.sound_weather_windinside),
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

    private val _savedMixes = mutableStateListOf<SavedMix>()
    val savedMixes: List<SavedMix> get() = _savedMixes

    private val activePlayers = mutableMapOf<String, ExoPlayer>()
    private val panProcessors = mutableMapOf<String, StereoPanAudioProcessor>()
    private val fadeInJobs = mutableMapOf<String, Job>()

    private val _remainingTimeSeconds = mutableStateOf<Int?>(null)
    val remainingTimeSeconds: State<Int?> get() = _remainingTimeSeconds

    private val _masterVolume = mutableFloatStateOf(1.0f)
    val masterVolume: State<Float> get() = _masterVolume

    private val _playbackError = mutableStateOf<Pair<Long, String>?>(null)
    val playbackError: State<Pair<Long, String>?> get() = _playbackError
    private var playbackErrorSeq = 0L

    private fun emitPlaybackError(label: String) {
        playbackErrorSeq += 1L
        _playbackError.value = playbackErrorSeq to label
    }

    fun clearPlaybackError() {
        _playbackError.value = null
    }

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
                        notifyExternalSurfaces(ctx)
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
        val savedPans = prefs.getSoundPans()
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
                volumeState = mutableFloatStateOf(savedVolumes[key] ?: 1.0f),
                panState = mutableFloatStateOf(savedPans[key] ?: 0.0f),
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
                volumeState = mutableFloatStateOf(savedVolumes[entry.id] ?: 1.0f),
                panState = mutableFloatStateOf(savedPans[entry.id] ?: 0.0f),
                isFavorite = mutableStateOf(entry.id in favorites),
                isCustom = true,
                customFilePath = customRepo.getFile(entry).absolutePath
            )
        }

        _savedMixes.clear()
        _savedMixes.addAll(prefs.getSavedMixes())

        isInitialized = true
    }

    fun getAllMixes(context: Context): List<SavedMix> {
        val builtIn = listOf(
            SavedMix(
                id = "preset_forest_stream",
                name = context.getString(R.string.preset_forest_stream),
                sounds = listOf(
                    MixSoundState("water_mountainstream", volume = 0.72f, pan = -0.35f),
                    MixSoundState("birds", volume = 0.50f, pan = 0.35f),
                    MixSoundState("forest_night", volume = 0.35f, pan = 0.0f)
                ),
                isBuiltIn = true
            ),
            SavedMix(
                id = "preset_cozy_bonfire",
                name = context.getString(R.string.preset_cozy_bonfire),
                sounds = listOf(
                    MixSoundState("forest_bonfire", volume = 0.80f, pan = 0.0f),
                    MixSoundState("weather_winter", volume = 0.38f, pan = -0.30f),
                    MixSoundState("forest_night", volume = 0.45f, pan = 0.30f)
                ),
                isBuiltIn = true
            ),
            SavedMix(
                id = "preset_ocean_night",
                name = context.getString(R.string.preset_ocean_night),
                sounds = listOf(
                    MixSoundState("water_seacliffs", volume = 0.75f, pan = 0.0f),
                    MixSoundState("birds_seagulls", volume = 0.32f, pan = 0.45f),
                    MixSoundState("animals_humpbackwhale", volume = 0.45f, pan = -0.40f)
                ),
                isBuiltIn = true
            ),
            SavedMix(
                id = "preset_rainy_tent",
                name = context.getString(R.string.preset_rainy_tent),
                sounds = listOf(
                    MixSoundState("rain_tent", volume = 0.78f, pan = 0.0f),
                    MixSoundState("animals_crickets", volume = 0.34f, pan = -0.35f),
                    MixSoundState("birds_owl", volume = 0.28f, pan = 0.40f)
                ),
                isBuiltIn = true
            ),
            SavedMix(
                id = "preset_fireside_evening",
                name = context.getString(R.string.preset_fireside_evening),
                sounds = listOf(
                    MixSoundState("ambience_fireplace", volume = 0.80f, pan = 0.0f),
                    MixSoundState("rain_summer", volume = 0.45f, pan = -0.30f),
                    MixSoundState("ambience_catpurr", volume = 0.35f, pan = 0.35f)
                ),
                isBuiltIn = true
            )
        )
        return _savedMixes.toList() + builtIn
    }

    fun saveCurrentAsMix(name: String, context: Context): SavedMix? {
        val trimmed = name.trim().take(48)
        if (trimmed.isBlank()) return null
        val active = getActiveSounds()
        if (active.isEmpty()) return null
        val mix = SavedMix(
            id = "mix_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            name = trimmed,
            sounds = active.map { MixSoundState(it.key, it.volume, it.pan) },
            isBuiltIn = false
        )
        _savedMixes.add(0, mix)
        SoundPreferences(context.applicationContext).saveMixes(_savedMixes)
        return mix
    }

    fun renameMix(id: String, newName: String, context: Context): Boolean {
        val trimmed = newName.trim().take(48)
        if (trimmed.isBlank()) return false
        val index = _savedMixes.indexOfFirst { it.id == id }
        if (index < 0) return false
        _savedMixes[index] = _savedMixes[index].copy(name = trimmed)
        SoundPreferences(context.applicationContext).saveMixes(_savedMixes)
        return true
    }

    fun deleteMix(id: String, context: Context): Boolean {
        val removed = _savedMixes.removeAll { it.id == id }
        if (removed) {
            SoundPreferences(context.applicationContext).saveMixes(_savedMixes)
        }
        return removed
    }

    fun applyMix(mix: SavedMix, context: Context): Boolean {
        val appContext = context.applicationContext
        val targets = mix.sounds.mapNotNull { state ->
            getButtonDataByKey(state.key)?.let { it to state }
        }
        if (targets.isEmpty()) return false
        if (!requestAudioFocus(appContext)) return false
        transientlyPausedKeys = emptySet()

        val targetKeys = targets.map { it.first.key }.toSet()
        _mediaPlayersMap.values
            .filter { it.isPlaying.value && it.key !in targetKeys }
            .forEach { old ->
                releasePlayer(old.key)
                old.isPlaying.value = false
                old.lastPosition = 0
            }

        targets.forEach { (buttonData, state) ->
            buttonData.volume = state.volume.coerceIn(0f, 1f)
            buttonData.pan = state.pan.coerceIn(-1f, 1f)
            panProcessors[buttonData.key]?.setPan(buttonData.pan)
            if (!buttonData.isPlaying.value) {
                prepareAndStartMediaPlayer(buttonData, appContext, syncService = false)
            } else {
                fadeInJobs.remove(buttonData.key)?.cancel()
                activePlayers[buttonData.key]?.volume = effectiveVolume(buttonData.volume)
            }
        }
        persistSoundVolumes()
        persistSoundPans()
        val started = isAnySoundPlaying()
        if (started) {
            SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingKeys())
            ForegroundService.sync(appContext)
            notifyExternalSurfaces(appContext)
        } else {
            abandonAudioFocus(appContext)
        }
        return started
    }

    fun playRandomMix(context: Context): List<ButtonData> {
        val appContext = context.applicationContext
        val builtIn = _mediaPlayersMap.values.filterNot { it.isCustom }
        val categories = listOf(
            builtIn.filter { it.fileName.startsWith("rain_") },
            builtIn.filter { it.fileName.startsWith("water_") || it.fileName == "weather_lakesounds" },
            builtIn.filter { it.fileName.startsWith("forest_") },
            builtIn.filter { it.fileName.startsWith("weather_") && it.fileName != "weather_lakesounds" },
            builtIn.filter { it.fileName.startsWith("bird") },
            builtIn.filter { it.fileName.startsWith("animal") },
            builtIn.filter { it.fileName.startsWith("ambience_") },
            builtIn.filter { it.fileName.startsWith("noise_") }
        ).filter { it.isNotEmpty() }.shuffled()

        val count = if (Random.nextBoolean()) 3 else 2
        val chosen = categories.take(count).map { it.random() }
        if (chosen.isEmpty() || !requestAudioFocus(appContext)) return emptyList()

        val pans = when (chosen.size) {
            2 -> listOf(-0.35f, 0.35f)
            3 -> listOf(-0.45f, 0.0f, 0.45f)
            else -> List(chosen.size) { 0f }
        }
        val stateMix = SavedMix(
            id = "random",
            name = "Random",
            sounds = chosen.mapIndexed { idx, data ->
                MixSoundState(
                    key = data.key,
                    volume = (0.45f + Random.nextFloat() * 0.35f),
                    pan = pans[idx]
                )
            },
            isBuiltIn = true
        )
        return if (applyMix(stateMix, appContext)) chosen else emptyList()
    }

    fun exportBackupJson(context: Context): String {
        val prefs = SoundPreferences(context.applicationContext)
        val backup = PurgaBackup(
            favorites = prefs.getFavorites(),
            volumes = prefs.getSoundVolumes(),
            pans = prefs.getSoundPans(),
            masterVolume = prefs.getMasterVolume(),
            savedMixes = _savedMixes.toList()
        )
        return SavedMixCodec.encodeBackup(backup)
    }

    fun importBackupJson(json: String, context: Context): Result<Int> = runCatching {
        val backup = SavedMixCodec.decodeBackup(json) ?: error("Invalid backup file")
        val appContext = context.applicationContext
        val prefs = SoundPreferences(appContext)

        prefs.saveFavorites(backup.favorites)
        prefs.saveSoundVolumes(backup.volumes)
        prefs.saveSoundPans(backup.pans)
        prefs.setMasterVolume(backup.masterVolume)
        _masterVolume.floatValue = backup.masterVolume

        _mediaPlayersMap.values.forEach { data ->
            data.isFavorite.value = data.key in backup.favorites
            data.volume = backup.volumes[data.key] ?: 1.0f
            data.pan = backup.pans[data.key] ?: 0.0f
            panProcessors[data.key]?.setPan(data.pan)
        }
        applyAllVolumes()

        val existingIds = _savedMixes.map { it.id }.toMutableSet()
        var importedCount = 0
        backup.savedMixes.forEach { mix ->
            if (mix.id !in existingIds) {
                _savedMixes.add(mix)
                existingIds.add(mix.id)
                importedCount++
            }
        }
        prefs.saveMixes(_savedMixes)
        importedCount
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
            notifyExternalSurfaces(context)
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
        buttonData.isFavorite.value = !buttonData.isFavorite.value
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
        _mediaPlayersMap.values
            .filter { it.isPlaying.value && it.key !in favoriteKeys }
            .forEach { nonFav ->
                releasePlayer(nonFav.key)
                nonFav.isPlaying.value = false
                nonFav.lastPosition = 0
            }

        favorites.forEach { buttonData ->
            if (!buttonData.isPlaying.value) {
                prepareAndStartMediaPlayer(buttonData, appContext, syncService = false)
            }
        }
        val started = isAnySoundPlaying()
        if (started) {
            SoundPreferences(appContext).savePlayingSounds(getCurrentlyPlayingKeys())
            ForegroundService.sync(appContext)
            notifyExternalSurfaces(appContext)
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
                volumeState = mutableFloatStateOf(1.0f),
                panState = mutableFloatStateOf(0.0f),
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
                notifyExternalSurfaces(appContext)
            }
        }
        return updated
    }

    fun deleteCustomSound(key: String, context: Context): Boolean {
        val appContext = context.applicationContext
        val existing = _mediaPlayersMap[key] ?: return false
        if (!existing.isCustom) return false
        val wasPlaying = existing.isPlaying.value
        releasePlayer(key)
        existing.isPlaying.value = false
        existing.lastPosition = 0
        transientlyPausedKeys = transientlyPausedKeys - key
        _mediaPlayersMap.remove(key)
        val deleted = CustomSoundRepository(appContext).delete(key)

        val prefs = SoundPreferences(appContext)
        prefs.savePlayingSounds(prefs.getPlayingSounds() - key)
        prefs.saveFavorites(prefs.getFavorites() - key)
        prefs.saveSoundVolumes(prefs.getSoundVolumes() - key)
        prefs.saveSoundPans(prefs.getSoundPans() - key)

        val cleanedMixes = _savedMixes.mapNotNull { mix ->
            val filteredSounds = mix.sounds.filterNot { it.key == key }
            if (filteredSounds.isEmpty()) null else mix.copy(sounds = filteredSounds)
        }
        if (cleanedMixes != _savedMixes.toList()) {
            _savedMixes.clear()
            _savedMixes.addAll(cleanedMixes)
            prefs.saveMixes(_savedMixes)
        }

        if (wasPlaying) {
            if (!isAnySoundPlaying()) {
                abandonAudioFocus(appContext)
            }
            ForegroundService.sync(appContext)
            notifyExternalSurfaces(appContext)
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

    fun setPan(buttonData: ButtonData, pan: Float, persist: Boolean = false) {
        val clamped = pan.coerceIn(-1f, 1f)
        buttonData.pan = clamped
        panProcessors[buttonData.key]?.setPan(clamped)
        if (persist) {
            persistSoundPans()
        }
    }

    fun persistSoundVolumes() {
        val ctx = appContextRef ?: return
        val volumes = _mediaPlayersMap.values
            .filter { it.volume != 1.0f }
            .associate { it.key to it.volume }
        SoundPreferences(ctx).saveSoundVolumes(volumes)
    }

    fun persistSoundPans() {
        val ctx = appContextRef ?: return
        val pans = _mediaPlayersMap.values
            .filter { it.pan != 0.0f }
            .associate { it.key to it.pan }
        SoundPreferences(ctx).saveSoundPans(pans)
    }

    fun resetAllVolumes(context: Context) {
        val appContext = context.applicationContext
        _mediaPlayersMap.values.forEach { buttonData ->
            buttonData.volume = 1.0f
            buttonData.pan = 0.0f
            panProcessors[buttonData.key]?.setPan(0f)
        }
        _masterVolume.floatValue = 1.0f
        applyAllVolumes()
        val prefs = SoundPreferences(appContext)
        prefs.resetSoundVolumes()
        prefs.resetSoundPans()
        prefs.setMasterVolume(1.0f)
    }

    fun onMixWithOtherAppsChanged(mixEnabled: Boolean, context: Context) {
        val appContext = context.applicationContext
        if (mixEnabled) {
            abandonAudioFocus(appContext)
        } else if (isAnySoundPlaying() && !requestAudioFocus(appContext)) {
            pauseAllPlayers(appContext, keepPausedNotification = true, abandonFocus = false)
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
        panProcessors.remove(key)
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
        // Preserve the last played sound when pausing the final active track individually
        // so reopening the app and tapping Play restores it.
        if (activeKeys.isNotEmpty()) {
            SoundPreferences(appContext).savePlayingSounds(activeKeys)
        } else {
            transientlyPausedKeys = emptySet()
            timerFadeMultiplier = 1f
            abandonAudioFocus(appContext)
        }
        ForegroundService.sync(appContext)
        notifyExternalSurfaces(appContext)
    }

    fun pauseAllPlayers(
        context: Context,
        keepPausedNotification: Boolean = true,
        abandonFocus: Boolean = true,
        updateService: Boolean = true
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

        if (updateService) {
            if (keepPausedNotification) {
                ForegroundService.showPausedNotification(appContext)
            } else {
                ForegroundService.stop(appContext)
            }
        }
        notifyExternalSurfaces(appContext)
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
        notifyExternalSurfaces(appContext)
    }

    fun resumePlayers(context: Context, syncService: Boolean = true): Boolean {
        val appContext = context.applicationContext
        appContextRef = appContext
        val playingSoundKeys = SoundPreferences(appContext).getPlayingSounds()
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
        notifyExternalSurfaces(appContext)
        return started
    }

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
            val panProcessor = StereoPanAudioProcessor().apply { setPan(buttonData.pan) }

            val renderersFactory = object : DefaultRenderersFactory(appContext) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink = DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(panProcessor))
                    .build()
            }

            val player = ExoPlayer.Builder(appContext, renderersFactory)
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
                            buttonData.lastPosition = 0
                            emitPlaybackError(buttonData.label)
                            val activeKeys = getCurrentlyPlayingKeys()
                            if (activeKeys.isNotEmpty()) {
                                SoundPreferences(appContext).savePlayingSounds(activeKeys)
                            } else {
                                abandonAudioFocus(appContext)
                            }
                            ForegroundService.sync(appContext)
                            notifyExternalSurfaces(appContext)
                        }
                    })
                    setMediaItem(MediaItem.fromUri(mediaUri))
                    if (buttonData.lastPosition > 0) {
                        seekTo(buttonData.lastPosition.toLong())
                    }
                    playWhenReady = true
                    prepare()
                }

            panProcessors[key] = panProcessor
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
            notifyExternalSurfaces(appContext)
        } catch (e: Exception) {
            Timber.e(e, "Error starting ExoPlayer for: ${buttonData.fileName}")
            releasePlayer(key)
            buttonData.isPlaying.value = false
            buttonData.lastPosition = 0
            emitPlaybackError(buttonData.label)
            val activeKeys = getCurrentlyPlayingKeys()
            if (activeKeys.isNotEmpty()) {
                SoundPreferences(appContext).savePlayingSounds(activeKeys)
            } else {
                abandonAudioFocus(appContext)
            }
            if (syncService) {
                ForegroundService.sync(appContext)
            }
            notifyExternalSurfaces(appContext)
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
            val wasPlaying = isAnySoundPlaying()
            stopAllPlayers(appContext, cancelTimer = false)
            if (wasPlaying) {
                showTimerEndNotification(appContext)
            }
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

    @VisibleForTesting
    internal fun resetForTesting() {
        timerJob?.cancel()
        timerJob = null
        timerEndElapsedMs = 0L
        timerFadeMultiplier = 1f
        _remainingTimeSeconds.value = null
        fadeInJobs.values.forEach { it.cancel() }
        fadeInJobs.clear()
        activePlayers.keys.toList().forEach { releasePlayer(it) }
        panProcessors.clear()
        _mediaPlayersMap.clear()
        _savedMixes.clear()
        _masterVolume.floatValue = 1.0f
        _playbackError.value = null
        transientlyPausedKeys = emptySet()
        hasAudioFocus = false
        isDucked = false
        isInitialized = false
        audioFocusRequest = null
        appContextRef = null
    }

    private fun notifyExternalSurfaces(context: Context) {
        PurgaTileService.requestUpdate(context)
        PurgaWidgetProvider.updateAll(context)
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
