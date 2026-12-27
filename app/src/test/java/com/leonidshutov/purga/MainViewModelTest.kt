package com.leonidshutov.purga

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainViewModelTest {

    private lateinit var app: Application
    private lateinit var prefs: SoundPreferences

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        SoundManager.resetForTesting()
        SoundManager.initialize(app)
        prefs = SoundPreferences(app)
    }

    @After
    fun tearDown() {
        SoundManager.resetForTesting()
    }

    @Test
    fun initialize_doesNotAutoResumeLaterAfterStartingWithSettingOff() {
        prefs.savePlayingSounds(setOf("birds"))
        prefs.setAutoResumeOnLaunch(false)

        val viewModel = MainViewModel()
        viewModel.initialize(app)
        assertFalse(SoundManager.isAnySoundPlaying())
        assertNull(shadowOf(app).nextStartedService)

        // Simulate user enabling auto-resume in Settings and then rotating / toggling dark mode.
        viewModel.setAutoResumeOnLaunch(true)
        viewModel.initialize(app)

        assertFalse(SoundManager.isAnySoundPlaying())
        assertNull(SoundManager.playbackError.value)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun initialize_doesNotAutoResumeLaterAfterStartingWhileAlreadyPlaying() {
        prefs.savePlayingSounds(setOf("birds"))
        prefs.setAutoResumeOnLaunch(true)
        val birds = SoundManager.getButtonDataByKey("birds")!!
        birds.isPlaying.value = true

        val viewModel = MainViewModel()
        viewModel.initialize(app)

        // User stops playback, then rotates device or toggles dark mode (calling initialize() again).
        birds.isPlaying.value = false
        shadowOf(app).clearStartedServices()
        viewModel.initialize(app)

        assertFalse(SoundManager.isAnySoundPlaying())
        assertNull(SoundManager.playbackError.value)
        assertNull(shadowOf(app).nextStartedService)
    }
}
