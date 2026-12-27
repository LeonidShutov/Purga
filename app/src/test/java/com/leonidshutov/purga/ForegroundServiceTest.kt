package com.leonidshutov.purga

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ForegroundServiceTest {

    private lateinit var app: Application
    private var controller: ServiceController<ForegroundService>? = null

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        SoundManager.resetForTesting()
        SoundManager.initialize(app)
    }

    @After
    fun tearDown() {
        controller?.destroy()
        controller = null
        SoundManager.resetForTesting()
    }

    @Test
    fun sync_whenPlaying_promotesForegroundWithPauseAction() {
        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true
        val service = startWithAction(ForegroundService.ACTION_SYNC)
        val shadow = shadowOf(service)

        assertTrue(ForegroundService.isRunning)
        assertFalse(shadow.isStoppedBySelf)
        assertNotNull(shadow.lastForegroundNotification)
        assertEquals(ForegroundService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        val actionTitles = shadow.lastForegroundNotification.actions.map { it.title.toString() }
        assertTrue(actionTitles.contains(app.getString(R.string.pause)))
    }

    @Test
    fun sync_whenNotPlaying_stopsSelfAndCancelsNotification() {
        val service = startWithAction(ForegroundService.ACTION_SYNC)
        assertTrue(shadowOf(service).isStoppedBySelf)
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun pause_keepsServiceInForegroundUntilTimeoutThenDetaches() {
        SoundPreferences(app).savePlayingSounds(setOf("birds"))
        val service = startWithAction(ForegroundService.ACTION_PAUSE)
        val shadow = shadowOf(service)

        assertTrue(ForegroundService.isRunning)
        assertFalse(shadow.isStoppedBySelf)
        assertNotNull(shadow.lastForegroundNotification)
        assertFalse(shadow.isForegroundStopped)
        val actionTitles = shadow.lastForegroundNotification.actions.map { it.title.toString() }
        assertTrue(actionTitles.contains(app.getString(R.string.play)))

        // Just before the 10-minute grace period, it must still be foreground.
        shadowOf(Looper.getMainLooper()).idleFor(ForegroundService.PAUSED_FGS_TIMEOUT_MS - 1_000L, TimeUnit.MILLISECONDS)
        assertFalse(shadow.isForegroundStopped)

        // At the 10-minute mark, it detaches cleanly while keeping the notification visible.
        shadowOf(Looper.getMainLooper()).idleFor(2_000L, TimeUnit.MILLISECONDS)
        assertTrue(shadow.isForegroundStopped)
        assertFalse(shadow.isStoppedBySelf)
    }

    @Test
    fun pause_withNoSavedSounds_stopsSelfImmediately() {
        val service = startWithAction(ForegroundService.ACTION_PAUSE)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun stopAll_stopsPlaybackCancelsNotificationAndStopsSelf() {
        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true
        val service = startWithAction(ForegroundService.ACTION_SYNC)
        service.onStartCommand(Intent().apply { action = ForegroundService.ACTION_STOP_ALL }, 0, 2)

        assertFalse(SoundManager.isAnySoundPlaying())
        assertTrue(shadowOf(service).isStoppedBySelf)
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun onTaskRemoved_stopsPlaybackCancelsNotificationAndStopsSelf() {
        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true
        val service = startWithAction(ForegroundService.ACTION_SYNC)
        val mainIntent = Intent().setComponent(
            android.content.ComponentName(app, MainActivity::class.java)
        )
        service.onTaskRemoved(mainIntent)

        assertFalse(SoundManager.isAnySoundPlaying())
        assertTrue(shadowOf(service).isStoppedBySelf)
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun onTaskRemoved_ignoresTransientTileStartActivity() {
        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true
        val service = startWithAction(ForegroundService.ACTION_SYNC)
        val tileIntent = Intent().setComponent(
            android.content.ComponentName(app, TileStartActivity::class.java)
        )
        service.onTaskRemoved(tileIntent)

        assertTrue(SoundManager.isAnySoundPlaying())
        assertFalse(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun onDestroy_clearsIsRunningFlag() {
        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true
        startWithAction(ForegroundService.ACTION_SYNC)
        assertTrue(ForegroundService.isRunning)

        controller?.destroy()
        controller = null
        assertFalse(ForegroundService.isRunning)
    }

    @Test
    fun syncAfterPause_cancelsPendingPausedTimeout() {
        SoundPreferences(app).savePlayingSounds(setOf("birds"))
        val service = startWithAction(ForegroundService.ACTION_PAUSE)
        val shadow = shadowOf(service)
        assertFalse(shadow.isForegroundStopped)

        // Transition back to playing before the timeout expires.
        SoundManager.getButtonDataByKey("birds")!!.isPlaying.value = true
        service.onStartCommand(Intent().apply { action = ForegroundService.ACTION_SYNC }, 0, 2)

        shadowOf(Looper.getMainLooper()).idleFor(ForegroundService.PAUSED_FGS_TIMEOUT_MS + 5_000L, TimeUnit.MILLISECONDS)
        assertFalse(shadow.isForegroundStopped)
        assertFalse(shadow.isStoppedBySelf)
    }

    private fun startWithAction(action: String): ForegroundService {
        val intent = Intent(app, ForegroundService::class.java).apply { this.action = action }
        val ctrl = Robolectric.buildService(ForegroundService::class.java, intent)
            .create()
            .startCommand(0, 1)
        controller = ctrl
        return ctrl.get()
    }
}
