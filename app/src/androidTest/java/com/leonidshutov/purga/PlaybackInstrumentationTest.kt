package com.leonidshutov.purga

import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real-device / emulator instrumentation tests covering areas Robolectric cannot validate:
 * actual bundled Opus resource integrity, ExoPlayer decoding & StereoPanAudioProcessor,
 * and ForegroundService promotion from a real foreground Activity.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackInstrumentationTest {

    private lateinit var context: Context
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Before
    fun setUp() {
        context = instrumentation.targetContext
        instrumentation.runOnMainSync {
            SoundManager.resetForTesting()
            SoundManager.initialize(context)
        }
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync {
            SoundManager.stopAllPlayers(context, stopService = true)
            SoundManager.resetForTesting()
        }
    }

    @Test
    fun allBundledRawAudioResourcesExistAndAreNonEmpty() {
        assertEquals(48, SoundManager.mediaPlayersMap.size)
        SoundManager.mediaPlayersMap.values.forEach { buttonData ->
            context.resources.openRawResourceFd(buttonData.rawResourceId).use { fd ->
                assertTrue("Raw resource ${buttonData.fileName} is empty", fd.length > 0L)
            }
        }
    }

    @Test
    fun realExoPlayerPlaysPansPausesAndStopsWithoutErrors() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val birds = SoundManager.getButtonDataByKey("birds")!!
            instrumentation.runOnMainSync {
                SoundManager.setPan(birds, -0.5f, persist = false)
                SoundManager.prepareAndStartMediaPlayer(birds, context)
            }

            // Wait for ExoPlayer to prepare & ForegroundService to start on real Android.
            val deadline = SystemClock.elapsedRealtime() + 5_000L
            while (SystemClock.elapsedRealtime() < deadline && !ForegroundService.isRunning) {
                Thread.sleep(100)
            }

            assertTrue("Expected birds to be playing", birds.isPlaying.value)
            assertNull("Unexpected playback error: ${SoundManager.playbackError.value}", SoundManager.playbackError.value)
            assertTrue("Expected ForegroundService to be running", ForegroundService.isRunning)

            // Let real audio decode briefly so StereoPanAudioProcessor processes real PCM buffers.
            Thread.sleep(1_500L)
            assertNull("Unexpected playback error after decode: ${SoundManager.playbackError.value}", SoundManager.playbackError.value)

            instrumentation.runOnMainSync {
                SoundManager.pauseAllPlayers(context, keepPausedNotification = true)
            }
            assertFalse(birds.isPlaying.value)
            assertTrue("Expected ForegroundService to remain alive while paused", ForegroundService.isRunning)

            instrumentation.runOnMainSync {
                SoundManager.stopAllPlayers(context, stopService = true)
            }
            assertFalse(SoundManager.isAnySoundPlaying())
        }
    }
}
