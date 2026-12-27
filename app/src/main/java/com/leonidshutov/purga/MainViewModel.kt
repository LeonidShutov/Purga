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
    val savedMixes get() = SoundManager.savedMixes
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

    private val _lastCustomTimerMinutes = mutableStateOf<Int?>(null)
    val lastCustomTimerMinutes: State<Int?> get() = _lastCustomTimerMinutes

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
        _lastCustomTimerMinutes.value = prefs.getLastCustomTimerMinutes()

        if (!didAutoResume) {
            didAutoResume = true
            if (_autoResumeOnLaunch.value && !SoundManager.isAnySoundPlaying()) {
                SoundManager.resumePlayers(appContext)
            }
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

    fun pauseSound(buttonData: ButtonData, context: Context) {
        SoundManager.pauseSound(buttonData, context)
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

    fun setPan(buttonData: ButtonData, pan: Float, persist: Boolean = false) {
        SoundManager.setPan(buttonData, pan, persist = persist)
    }

    fun persistSoundPans() {
        SoundManager.persistSoundPans()
    }

    fun resetAllVolumes(context: Context) {
        SoundManager.resetAllVolumes(context)
    }

    fun getAllMixes(context: Context): List<SavedMix> =
        SoundManager.getAllMixes(context)

    fun saveCurrentAsMix(name: String, context: Context): SavedMix? =
        SoundManager.saveCurrentAsMix(name, context)

    fun renameMix(id: String, newName: String, context: Context): Boolean =
        SoundManager.renameMix(id, newName, context)

    fun deleteMix(id: String, context: Context): Boolean =
        SoundManager.deleteMix(id, context)

    fun applyMix(mix: SavedMix, context: Context): Boolean =
        SoundManager.applyMix(mix, context)

    fun playRandomMix(context: Context): List<ButtonData> =
        SoundManager.playRandomMix(context)

    fun importCustomSound(uri: Uri, context: Context): Result<ButtonData> =
        SoundManager.importCustomSound(uri, context)

    fun renameCustomSound(key: String, newName: String, context: Context): Boolean =
        SoundManager.renameCustomSound(key, newName, context)

    fun deleteCustomSound(key: String, context: Context): Boolean =
        SoundManager.deleteCustomSound(key, context)

    fun exportBackupJson(context: Context): String =
        SoundManager.exportBackupJson(context)

    fun importBackupJson(json: String, context: Context): Result<Int> =
        SoundManager.importBackupJson(json, context)

    fun stopAllPlayers(context: Context) {
        SoundManager.stopAllPlayers(context)
    }

    fun resumePlayers(context: Context): Boolean =
        SoundManager.resumePlayers(context)

    fun startTimer(minutes: Int, context: Context, isCustom: Boolean = false) {
        if (isCustom) {
            _lastCustomTimerMinutes.value = minutes
            soundPreferences?.setLastCustomTimerMinutes(minutes)
        }
        SoundManager.startSleepTimer(minutes, context)
    }

    fun addTimerMinutes(extraMinutes: Int, context: Context) {
        SoundManager.addSleepTimerMinutes(extraMinutes, context)
    }

    fun cancelTimer() {
        SoundManager.cancelSleepTimer()
    }
}
