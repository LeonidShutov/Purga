package com.leonidshutov.purga

import android.content.Context
import androidx.core.content.edit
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

    fun setPlayInBackground(enabled: Boolean) {
        sharedPreferences.edit { putBoolean(KEY_PLAY_IN_BACKGROUND, enabled) }
    }

    fun getPlayInBackground(): Boolean {
        return sharedPreferences.getBoolean(KEY_PLAY_IN_BACKGROUND, true)
    }

    companion object {
        private const val PREFS_NAME = "sound_prefs"
        private const val KEY_PLAYING_SOUNDS = "playing_sound_names"
        private const val KEY_PLAY_IN_BACKGROUND = "play_in_background"
    }
}