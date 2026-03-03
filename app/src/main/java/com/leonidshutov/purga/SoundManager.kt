package com.leonidshutov.purga

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.runtime.mutableStateMapOf
import timber.log.Timber

object SoundManager {
    private val _mediaPlayersMap = mutableStateMapOf<Int, ButtonData>()
    val mediaPlayersMap: Map<Int, ButtonData> get() = _mediaPlayersMap

    private var isInitialized = false

    fun initialize(context: Context) {
        if (isInitialized) return
        Timber.d("Initializing SoundManager")
        val soundResources = loadSoundResources(context)
        soundResources.forEach { (rawResourceId, fileName, label) ->
            try {
                val mediaPlayer = MediaPlayer.create(context, rawResourceId)
                if (mediaPlayer != null) {
                    mediaPlayer.isLooping = true
                    _mediaPlayersMap[rawResourceId] = ButtonData(
                        mediaPlayer = mediaPlayer,
                        context = context.applicationContext,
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
                    
                    val labelResId = context.resources.getIdentifier("sound_${fileName}", "string", context.packageName)
                    val label = if (labelResId != 0) context.getString(labelResId) else fileName
                    Timber.d("Loaded sound: resourceId=$resourceId, fileName=$fileName, label=$label")
                    soundResources.add(Triple(resourceId, fileName, label))
                }
            } catch (e: Exception) {
                Timber.e(e, "Error loading sound resource from field: ${field.name}")
            }
        }
        return soundResources
    }

    fun getButtonData(resourceId: Int): ButtonData? = _mediaPlayersMap[resourceId]

    fun stopAllPlayers(context: Context) {
        Timber.d("stopAllPlayers called")
        _mediaPlayersMap.values.forEach { buttonData ->
            if (buttonData.isPlaying.value) {
                buttonData.mediaPlayer.pause()
                buttonData.isPlaying.value = false
            }
            buttonData.mediaPlayer.seekTo(0)
            buttonData.lastPosition = 0
        }
        val soundPreferences = SoundPreferences(context)
        soundPreferences.savePlayingSounds(emptySet())
    }

    fun resumePlayers(context: Context) {
        val soundPreferences = SoundPreferences(context)
        val playingSounds = soundPreferences.getPlayingSounds()
        playingSounds.forEach { soundId ->
            _mediaPlayersMap[soundId]?.let { buttonData ->
                prepareAndStartMediaPlayer(buttonData, context)
            }
        }
    }

    fun prepareAndStartMediaPlayer(buttonData: ButtonData, context: Context) {
        val mediaPlayer = buttonData.mediaPlayer
        val rawResourceId = buttonData.rawResourceId

        try {
            mediaPlayer.reset()
            context.resources.openRawResourceFd(rawResourceId).use { rawFileDescriptor ->
                mediaPlayer.setDataSource(
                    rawFileDescriptor.fileDescriptor,
                    rawFileDescriptor.startOffset,
                    rawFileDescriptor.length
                )
                mediaPlayer.prepare()
                mediaPlayer.isLooping = true
                if (buttonData.lastPosition > 0) {
                    mediaPlayer.seekTo(buttonData.lastPosition)
                }
                mediaPlayer.start()
                buttonData.isPlaying.value = true
            }
        } catch (e: Exception) {
            Timber.e(e, "Error preparing or starting MediaPlayer for: ${buttonData.fileName}")
        }
    }
}
