package com.leonidshutov.purga

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import timber.log.Timber

class MainViewModel : ViewModel() {
    val mediaPlayersMap get() = SoundManager.mediaPlayersMap
    val remainingTimeSeconds: State<Int?> get() = SoundManager.remainingTimeSeconds
    val masterVolume: State<Float> get() = SoundManager.masterVolume

    private var soundPreferences: SoundPreferences? = null
    private var didAutoResume = false

    private val _playInBackground = mutableStateOf(true)
    val playInBackground: State<Boolean> get() = _playInBackground

    private val _fadeDurationSeconds = mutableIntStateOf(SoundPreferences.DEFAULT_FADE_SECONDS)
    val fadeDurationSeconds: State<Int> get() = _fadeDurationSeconds

    private val _mixWithOtherApps = mutableStateOf(false)
    val mixWithOtherApps: State<Boolean> get() = _mixWithOtherApps

    private val _autoResumeOnLaunch = mutableStateOf(false)
    val autoResumeOnLaunch: State<Boolean> get() = _autoResumeOnLaunch

    private val _keepScreenOn = mutableStateOf(false)
    val keepScreenOn: State<Boolean> get() = _keepScreenOn

    fun initialize(context: Context) {
        Timber.d("Initializing MainViewModel")
        val appContext = context.applicationContext
        SoundManager.initialize(context)
        val prefs = SoundPreferences(appContext).also { soundPreferences = it }
        _playInBackground.value = prefs.getPlayInBackground()
        _fadeDurationSeconds.intValue = prefs.getFadeDurationSeconds()
        _mixWithOtherApps.value = prefs.getMixWithOtherApps()
        _autoResumeOnLaunch.value = prefs.getAutoResumeOnLaunch()
        _keepScreenOn.value = prefs.getKeepScreenOn()

        if (!didAutoResume && _autoResumeOnLaunch.value && !SoundManager.isAnySoundPlaying()) {
            didAutoResume = true
            SoundManager.resumePlayers(appContext)
        }
    }

    fun setPlayInBackground(enabled: Boolean) {
        _playInBackground.value = enabled
        soundPreferences?.setPlayInBackground(enabled)
    }

    fun setFadeDurationSeconds(seconds: Int) {
        _fadeDurationSeconds.intValue = seconds
        soundPreferences?.setFadeDurationSeconds(seconds)
    }

    fun setMixWithOtherApps(enabled: Boolean, context: Context) {
        _mixWithOtherApps.value = enabled
        soundPreferences?.setMixWithOtherApps(enabled)
        SoundManager.onMixWithOtherAppsChanged(enabled, context)
    }

    fun setAutoResumeOnLaunch(enabled: Boolean) {
        _autoResumeOnLaunch.value = enabled
        soundPreferences?.setAutoResumeOnLaunch(enabled)
    }

    fun setKeepScreenOn(enabled: Boolean) {
        _keepScreenOn.value = enabled
        soundPreferences?.setKeepScreenOn(enabled)
    }

    fun setMasterVolume(volume: Float, context: Context) {
        SoundManager.setMasterVolume(volume, context)
    }

    fun toggleSound(buttonData: ButtonData, context: Context) {
        if (buttonData.isPlaying.value) {
            SoundManager.pauseSound(buttonData, context)
        } else {
            SoundManager.prepareAndStartMediaPlayer(buttonData, context)
        }
    }

    fun toggleFavorite(buttonData: ButtonData, context: Context) {
        SoundManager.toggleFavorite(buttonData, context)
    }

    fun playFavorites(context: Context): Boolean =
        SoundManager.playFavorites(context)

    fun setVolume(buttonData: ButtonData, volume: Float, persist: Boolean = false) {
        SoundManager.setVolume(buttonData, volume, persist = persist)
    }

    fun persistSoundVolumes() {
        SoundManager.persistSoundVolumes()
    }

    fun resetAllVolumes(context: Context) {
        SoundManager.resetAllVolumes(context)
    }

    fun importCustomSound(uri: Uri, context: Context): Result<ButtonData> =
        SoundManager.importCustomSound(uri, context)

    fun renameCustomSound(key: String, newName: String, context: Context): Boolean =
        SoundManager.renameCustomSound(key, newName, context)

    fun deleteCustomSound(key: String, context: Context): Boolean =
        SoundManager.deleteCustomSound(key, context)

    fun stopAllPlayers(context: Context) {
        SoundManager.stopAllPlayers(context)
    }

    fun resumePlayers(context: Context): Boolean =
        SoundManager.resumePlayers(context)

    fun startTimer(minutes: Int, context: Context) {
        SoundManager.startSleepTimer(minutes, context)
    }

    fun cancelTimer() {
        SoundManager.cancelSleepTimer()
    }
}
