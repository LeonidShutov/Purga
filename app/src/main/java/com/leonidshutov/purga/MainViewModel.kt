package com.leonidshutov.purga

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import timber.log.Timber

class MainViewModel : ViewModel() {
    val mediaPlayersMap get() = SoundManager.mediaPlayersMap

    private var soundPreferences: SoundPreferences? = null
    private var lastSavedPlayingSounds: Set<Int> = emptySet()

    private val _playInBackground = mutableStateOf(true)
    val playInBackground: State<Boolean> get() = _playInBackground

    fun initialize(context: Context) {
        Timber.d("Initializing MainViewModel")
        SoundManager.initialize(context)
        soundPreferences = SoundPreferences(context)
        _playInBackground.value = soundPreferences?.getPlayInBackground() ?: true
    }

    fun setPlayInBackground(enabled: Boolean) {
        _playInBackground.value = enabled
        soundPreferences?.setPlayInBackground(enabled)
    }

    fun stopAllPlayers(context: Context) {
        savePlayingSounds()
        SoundManager.stopAllPlayers(context)
    }

    fun resumePlayers(context: Context) {
        SoundManager.resumePlayers(context)
    }

    fun savePlayingSounds(saveLastSaved: Boolean = false) {
        val playingSounds = if (saveLastSaved) {
            lastSavedPlayingSounds
        } else {
            mediaPlayersMap.values
                .filter { it.isPlaying.value }
                .map { it.rawResourceId }
                .toSet()
        }
        lastSavedPlayingSounds = playingSounds
        Timber.d("Saving playing sounds: $playingSounds")
        soundPreferences?.savePlayingSounds(playingSounds)
    }

    fun prepareAndStartMediaPlayer(buttonData: ButtonData, context: Context) {
        SoundManager.prepareAndStartMediaPlayer(buttonData, context)
    }
}
