package com.leonidshutov.purga

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PurgaTileServiceTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        SoundManager.resetForTesting()
        SoundManager.initialize(app)
    }

    @After
    fun tearDown() {
        SoundManager.resetForTesting()
    }

    @Test
    fun tileStartActivity_finishesImmediatelyAfterHandlingLaunch() {
        val controller = Robolectric.buildActivity(TileStartActivity::class.java).create()
        val activity = controller.get()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun onClick_whenPlaying_pausesWithoutLaunchingActivity() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        birds.isPlaying.value = true

        var launched = false
        val service = Robolectric.buildService(RecordingTileService::class.java).create().get()
        service.onLaunch = { launched = true }

        service.onClick()

        assertFalse(SoundManager.isAnySoundPlaying())
        assertFalse(launched)
    }

    @Test
    fun onClick_whenIdle_launchesTileStartActivity() {
        var launched = false
        val service = Robolectric.buildService(RecordingTileService::class.java).create().get()
        service.onLaunch = { launched = true }

        service.onClick()

        assertTrue(launched)
    }

    private class RecordingTileService : PurgaTileService() {
        var onLaunch: (() -> Unit)? = null

        override fun launchTileStartActivity() {
            onLaunch?.invoke()
        }
    }
}
