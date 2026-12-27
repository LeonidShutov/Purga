package com.leonidshutov.purga

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PurgaWidgetProviderTest {

    private lateinit var app: Application
    private lateinit var receiver: WidgetActionReceiver

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        SoundManager.resetForTesting()
        SoundManager.initialize(app)
        receiver = WidgetActionReceiver()
    }

    @After
    fun tearDown() {
        SoundManager.resetForTesting()
    }

    @Test
    fun togglePlay_whenPlaying_pausesAllSounds() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        birds.isPlaying.value = true

        receiver.onReceive(app, Intent(PurgaWidgetProvider.ACTION_TOGGLE_PLAY))

        assertFalse(SoundManager.isAnySoundPlaying())
        assertEquals(setOf("birds"), SoundPreferences(app).getPlayingSounds())
    }

    @Test
    fun playFavorites_whenNoFavorites_doesNotCrashOrStartPlayback() {
        receiver.onReceive(app, Intent(PurgaWidgetProvider.ACTION_PLAY_FAVORITES))
        assertFalse(SoundManager.isAnySoundPlaying())
    }

    @Test
    fun playFavorites_whenFavoriteAlreadyPlaying_stopsNonFavorites() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        val rain = SoundManager.getButtonDataByKey("rain_roof")!!
        SoundManager.toggleFavorite(birds, app)
        birds.isPlaying.value = true
        rain.isPlaying.value = true

        receiver.onReceive(app, Intent(PurgaWidgetProvider.ACTION_PLAY_FAVORITES))

        assertTrue(birds.isPlaying.value)
        assertFalse(rain.isPlaying.value)
    }

    @Test
    fun nullOrUnknownAction_doesNothing() {
        receiver.onReceive(app, null)
        receiver.onReceive(app, Intent("com.example.UNKNOWN"))
        assertFalse(SoundManager.isAnySoundPlaying())
    }
}
