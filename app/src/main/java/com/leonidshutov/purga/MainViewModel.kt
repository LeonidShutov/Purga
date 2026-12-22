package com.leonidshutov.purga

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import timber.log.Timber

class MainViewModel : ViewModel() {
    val mediaPlayersMap get() = SoundManager.mediaPlayersMap
    val remainingTimeSeconds: State<Int?> get() = SoundManager.remainingTimeSeconds

    private var soundPreferences: SoundPreferences? = null

    private val _playInBackground = mutableStateOf(true)
    val playInBackground: State<Boolean> get() = _playInBackground

    fun initialize(context: Context) {
        Timber.d("Initializing MainViewModel")
        SoundManager.initialize(context)
        soundPreferences = SoundPreferences(context.applicationContext)
        _playInBackground.value = soundPreferences?.getPlayInBackground() ?: true
    }

    fun setPlayInBackground(enabled: Boolean) {
        _playInBackground.value = enabled
        soundPreferences?.setPlayInBackground(enabled)
    }

    fun toggleSound(buttonData: ButtonData, context: Context) {
        if (buttonData.isPlaying.value) {
            SoundManager.pauseSound(buttonData, context)
        } else {
            SoundManager.prepareAndStartMediaPlayer(buttonData, context)
        }
    }

    fun stopAllPlayers(context: Context) {
        SoundManager.stopAllPlayers(context)
    }

    fun resumePlayers(context: Context) {
        SoundManager.resumePlayers(context)
    }

    fun prepareAndStartMediaPlayer(buttonData: ButtonData, context: Context) {
        SoundManager.prepareAndStartMediaPlayer(buttonData, context)
    }

    fun startTimer(minutes: Int, context: Context) {
        SoundManager.startSleepTimer(minutes, context)
    }

    fun cancelTimer() {
        SoundManager.cancelSleepTimer()
    }
}
