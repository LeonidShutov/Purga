package com.leonidshutov.purga

import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaButtonReceiverTest {

    private lateinit var app: Application
    private lateinit var receiver: MediaButtonReceiver

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        SoundManager.resetForTesting()
        SoundManager.initialize(app)
        receiver = MediaButtonReceiver()
    }

    @After
    fun tearDown() {
        SoundManager.resetForTesting()
    }

    @Test
    fun playKey_startsForegroundServiceWithResumeAction() {
        receiver.onReceive(app, mediaKeyIntent(KeyEvent.KEYCODE_MEDIA_PLAY))
        val started = shadowOf(app).nextStartedService
        assertEquals(ForegroundService::class.java.name, started?.component?.className)
        assertEquals(ForegroundService.ACTION_RESUME, started?.action)
    }

    @Test
    fun pauseKey_whenPlayingSendsPauseAction_whenIdleDoesNothing() {
        receiver.onReceive(app, mediaKeyIntent(KeyEvent.KEYCODE_MEDIA_PAUSE))
        assertNull(shadowOf(app).nextStartedService)

        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true
        receiver.onReceive(app, mediaKeyIntent(KeyEvent.KEYCODE_MEDIA_PAUSE))
        val started = shadowOf(app).nextStartedService
        assertEquals(ForegroundService.ACTION_PAUSE, started?.action)
    }

    @Test
    fun playPauseAndHeadsetHook_toggleBasedOnPlaybackState() {
        receiver.onReceive(app, mediaKeyIntent(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertEquals(ForegroundService.ACTION_RESUME, shadowOf(app).nextStartedService?.action)

        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true
        receiver.onReceive(app, mediaKeyIntent(KeyEvent.KEYCODE_HEADSETHOOK))
        assertEquals(ForegroundService.ACTION_PAUSE, shadowOf(app).nextStartedService?.action)
    }

    @Test
    fun stopKey_whenPlayingSendsStopAll_whenIdleDoesNothing() {
        receiver.onReceive(app, mediaKeyIntent(KeyEvent.KEYCODE_MEDIA_STOP))
        assertNull(shadowOf(app).nextStartedService)

        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true
        receiver.onReceive(app, mediaKeyIntent(KeyEvent.KEYCODE_MEDIA_STOP))
        assertEquals(ForegroundService.ACTION_STOP_ALL, shadowOf(app).nextStartedService?.action)
    }

    @Test
    fun ignoresActionUpRepeatsAndUnrelatedActions() {
        receiver.onReceive(app, mediaKeyIntent(KeyEvent.KEYCODE_MEDIA_PLAY, action = KeyEvent.ACTION_UP))
        assertNull(shadowOf(app).nextStartedService)

        val repeatEvent = KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 1)
        val repeatIntent = Intent(Intent.ACTION_MEDIA_BUTTON).putExtra(Intent.EXTRA_KEY_EVENT, repeatEvent)
        receiver.onReceive(app, repeatIntent)
        assertNull(shadowOf(app).nextStartedService)

        receiver.onReceive(app, Intent("com.example.OTHER"))
        assertNull(shadowOf(app).nextStartedService)
    }

    private fun mediaKeyIntent(keyCode: Int, action: Int = KeyEvent.ACTION_DOWN): Intent =
        Intent(Intent.ACTION_MEDIA_BUTTON).apply {
            putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, keyCode))
        }
}
