package com.leonidshutov.purga

import android.content.Context
import androidx.core.content.edit
import org.json.JSONObject
import timber.log.Timber

class SoundPreferences(context: Context) {
    private val sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savePlayingSounds(soundKeys: Set<String>) {
        Timber.d("Saving playing sounds: $soundKeys")
        sharedPreferences.edit { putStringSet(KEY_PLAYING_SOUNDS, soundKeys.toSet()) }
    }

    fun getPlayingSounds(): Set<String> {
        val playingSounds = sharedPreferences.getStringSet(KEY_PLAYING_SOUNDS, emptySet())
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
        Timber.d("Retrieved playing sounds: $playingSounds")
        return playingSounds
    }

    fun saveFavorites(favoriteKeys: Set<String>) {
        sharedPreferences.edit { putStringSet(KEY_FAVORITES, favoriteKeys.toSet()) }
    }

    fun getFavorites(): Set<String> =
        sharedPreferences.getStringSet(KEY_FAVORITES, emptySet())
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()

    fun saveSoundVolumes(volumes: Map<String, Float>) {
        val obj = JSONObject()
        volumes.forEach { (key, value) ->
            obj.put(key, value.coerceIn(0f, 1f).toDouble())
        }
        sharedPreferences.edit { putString(KEY_SOUND_VOLUMES, obj.toString()) }
    }

    fun getSoundVolumes(): Map<String, Float> {
        val raw = sharedPreferences.getString(KEY_SOUND_VOLUMES, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val v = (obj.opt(key) as? Number)?.toDouble() ?: continue
                    if (v.isFinite()) {
                        put(key, v.toFloat().coerceIn(0f, 1f))
                    }
                }
            }
        }.getOrElse { emptyMap() }
    }

    fun resetSoundVolumes() {
        sharedPreferences.edit { remove(KEY_SOUND_VOLUMES) }
    }

    fun saveSoundPans(pans: Map<String, Float>) {
        val obj = JSONObject()
        pans.forEach { (key, value) ->
            obj.put(key, value.coerceIn(-1f, 1f).toDouble())
        }
        sharedPreferences.edit { putString(KEY_SOUND_PANS, obj.toString()) }
    }

    fun getSoundPans(): Map<String, Float> {
        val raw = sharedPreferences.getString(KEY_SOUND_PANS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val v = (obj.opt(key) as? Number)?.toDouble() ?: continue
                    if (v.isFinite()) {
                        put(key, v.toFloat().coerceIn(-1f, 1f))
                    }
                }
            }
        }.getOrElse { emptyMap() }
    }

    fun resetSoundPans() {
        sharedPreferences.edit { remove(KEY_SOUND_PANS) }
    }

    fun saveMixes(mixes: List<SavedMix>) {
        sharedPreferences.edit { putString(KEY_SAVED_MIXES, SavedMixCodec.encodeMixes(mixes)) }
    }

    fun getSavedMixes(): List<SavedMix> =
        SavedMixCodec.decodeMixes(sharedPreferences.getString(KEY_SAVED_MIXES, null))

    fun setLastCustomTimerMinutes(minutes: Int) {
        sharedPreferences.edit {
            putInt(KEY_LAST_CUSTOM_TIMER, minutes.coerceIn(SleepTimerUtils.MIN_MINUTES, SleepTimerUtils.MAX_MINUTES))
        }
    }

    fun getLastCustomTimerMinutes(): Int? {
        val value = sharedPreferences.getInt(KEY_LAST_CUSTOM_TIMER, -1)
        return value.takeIf { it in SleepTimerUtils.MIN_MINUTES..SleepTimerUtils.MAX_MINUTES }
    }

    fun setMasterVolume(volume: Float) {
        sharedPreferences.edit { putFloat(KEY_MASTER_VOLUME, volume.coerceIn(0f, 1f)) }
    }

    fun getMasterVolume(): Float =
        sharedPreferences.getFloat(KEY_MASTER_VOLUME, 1.0f).coerceIn(0f, 1f)

    fun setFadeDurationSeconds(seconds: Int) {
        sharedPreferences.edit { putInt(KEY_FADE_DURATION_SECONDS, seconds.coerceIn(0, 120)) }
    }

    fun getFadeDurationSeconds(): Int =
        sharedPreferences.getInt(KEY_FADE_DURATION_SECONDS, DEFAULT_FADE_SECONDS).coerceIn(0, 120)

    fun setMixWithOtherApps(enabled: Boolean) {
        sharedPreferences.edit { putBoolean(KEY_MIX_WITH_OTHER_APPS, enabled) }
    }

    fun getMixWithOtherApps(): Boolean =
        sharedPreferences.getBoolean(KEY_MIX_WITH_OTHER_APPS, false)

    fun setAutoResumeOnLaunch(enabled: Boolean) {
        sharedPreferences.edit { putBoolean(KEY_AUTO_RESUME, enabled) }
    }

    fun getAutoResumeOnLaunch(): Boolean =
        sharedPreferences.getBoolean(KEY_AUTO_RESUME, false)

    fun setKeepScreenOn(enabled: Boolean) {
        sharedPreferences.edit { putBoolean(KEY_KEEP_SCREEN_ON, enabled) }
    }

    fun getKeepScreenOn(): Boolean =
        sharedPreferences.getBoolean(KEY_KEEP_SCREEN_ON, false)

    fun setPlayInBackground(enabled: Boolean) {
        sharedPreferences.edit { putBoolean(KEY_PLAY_IN_BACKGROUND, enabled) }
    }

    fun getPlayInBackground(): Boolean =
        sharedPreferences.getBoolean(KEY_PLAY_IN_BACKGROUND, true)

    companion object {
        const val DEFAULT_FADE_SECONDS = 15
        val FADE_OPTIONS_SECONDS = listOf(0, 15, 30, 60)

        private const val PREFS_NAME = "sound_prefs"
        private const val KEY_PLAYING_SOUNDS = "playing_sound_names"
        private const val KEY_FAVORITES = "favorite_sound_keys"
        private const val KEY_SOUND_VOLUMES = "sound_volumes_json"
        private const val KEY_SOUND_PANS = "sound_pans_json"
        private const val KEY_SAVED_MIXES = "saved_mixes_json"
        private const val KEY_LAST_CUSTOM_TIMER = "last_custom_timer_minutes"
        private const val KEY_MASTER_VOLUME = "master_volume"
        private const val KEY_FADE_DURATION_SECONDS = "fade_duration_seconds"
        private const val KEY_MIX_WITH_OTHER_APPS = "mix_with_other_apps"
        private const val KEY_AUTO_RESUME = "auto_resume_on_launch"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_PLAY_IN_BACKGROUND = "play_in_background"
    }
}