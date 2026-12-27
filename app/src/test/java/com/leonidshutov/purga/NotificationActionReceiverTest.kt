package com.leonidshutov.purga

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationActionReceiverTest {

    private lateinit var app: Application
    private lateinit var receiver: NotificationActionReceiver

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        SoundManager.resetForTesting()
        SoundManager.initialize(app)
        receiver = NotificationActionReceiver()
    }

    @After
    fun tearDown() {
        SoundManager.resetForTesting()
    }

    @Test
    fun stopAll_whenServiceNotRunning_stopsPlayersAndCancelsNotification() {
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(ForegroundService.NOTIFICATION_ID, Notification.Builder(app, "test").build())
        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true

        receiver.onReceive(app, Intent().apply { action = ForegroundService.ACTION_STOP_ALL })

        assertFalse(SoundManager.isAnySoundPlaying())
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun resume_startsForegroundServiceWithResumeAction() {
        receiver.onReceive(app, Intent().apply { action = ForegroundService.ACTION_RESUME })
        val started = shadowOf(app).nextStartedService
        assertEquals(ForegroundService::class.java.name, started?.component?.className)
        assertEquals(ForegroundService.ACTION_RESUME, started?.action)
    }

    @Test
    fun pause_whenServiceNotRunning_fallsBackToStartForegroundSafely() {
        receiver.onReceive(app, Intent().apply { action = ForegroundService.ACTION_PAUSE })
        val started = shadowOf(app).nextStartedService
        assertEquals(ForegroundService::class.java.name, started?.component?.className)
        assertEquals(ForegroundService.ACTION_PAUSE, started?.action)
    }

    @Test
    fun addTimer15_whenServiceNotRunning_updatesSleepTimerDirectly() {
        receiver.onReceive(app, Intent().apply { action = ForegroundService.ACTION_ADD_TIMER_15 })
        val remaining = SoundManager.remainingTimeSeconds.value
        assertNotNull(remaining)
        assertTrue("Expected ~900s remaining, got $remaining", remaining!! in 895..900)
    }

    @Test
    fun nullOrUnknownAction_doesNothing() {
        receiver.onReceive(app, null)
        receiver.onReceive(app, Intent().apply { action = "UNKNOWN" })
        assertNull(shadowOf(app).nextStartedService)
        assertNull(SoundManager.remainingTimeSeconds.value)
    }
}
