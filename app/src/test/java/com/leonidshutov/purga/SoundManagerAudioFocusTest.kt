package com.leonidshutov.purga

import android.app.Application
import android.content.Context
import android.media.AudioManager
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundManagerAudioFocusTest {

    private lateinit var app: Application
    private lateinit var audioManager: AudioManager
    private lateinit var prefs: SoundPreferences

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        SoundManager.resetForTesting()
        SoundManager.initialize(app)
        prefs = SoundPreferences(app)
    }

    @After
    fun tearDown() {
        SoundManager.resetForTesting()
    }

    @Test
    fun transientFocusLoss_pausesForCallWithoutAbandoningFocus_thenGainAttemptsResume() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        SoundManager.toggleFavorite(birds, app)
        birds.isPlaying.value = true
        shadowOf(audioManager).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)

        // Acquire real AudioFocusRequest via playFavorites() without starting ExoPlayer.
        assertTrue(SoundManager.playFavorites(app))
        val listener = getFocusListener()

        // Simulate incoming phone call taking transient audio focus.
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(birds.isPlaying.value)
        assertEquals(setOf("birds"), prefs.getPlayingSounds())

        // Simulate call ending and Android returning AUDIOFOCUS_GAIN.
        // In Robolectric, prepareAndStartMediaPlayer tries to spin up ExoPlayer for R.raw.birds,
        // so either playback restarts (isPlaying == true) or playbackError emits—either proves
        // the resume path actually fired for "birds".
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(birds.isPlaying.value || SoundManager.playbackError.value?.second == birds.label)
    }

    @Test
    fun permanentFocusLoss_clearsTransientKeysSoLaterGainDoesNotResume() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        SoundManager.toggleFavorite(birds, app)
        birds.isPlaying.value = true
        assertTrue(SoundManager.playFavorites(app))
        val listener = getFocusListener()

        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(birds.isPlaying.value)

        // Another music player takes permanent focus during the pause.
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS)
        SoundManager.clearPlaybackError()

        // Later AUDIOFOCUS_GAIN must NOT auto-restart playback.
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(birds.isPlaying.value)
        assertTrue(SoundManager.playbackError.value == null)
    }

    @Test
    fun stopAllDuringCall_preventsAutoResumeWhenCallEnds() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        SoundManager.toggleFavorite(birds, app)
        birds.isPlaying.value = true
        assertTrue(SoundManager.playFavorites(app))
        val listener = getFocusListener()

        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(birds.isPlaying.value)

        SoundManager.stopAllPlayers(app, stopService = false)
        SoundManager.clearPlaybackError()

        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(birds.isPlaying.value)
        assertTrue(SoundManager.playbackError.value == null)
    }

    private fun getFocusListener(): AudioManager.OnAudioFocusChangeListener {
        val field = SoundManager::class.java.getDeclaredField("audioFocusChangeListener")
        field.isAccessible = true
        val listener = field.get(SoundManager) as? AudioManager.OnAudioFocusChangeListener
        assertNotNull(listener)
        return listener!!
    }
}
