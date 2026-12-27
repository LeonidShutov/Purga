package com.leonidshutov.purga

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LanguageThemeAndTimerTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit { clear() }
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        SoundManager.resetForTesting()
        SoundManager.initialize(app)
    }

    @After
    fun tearDown() {
        SoundManager.resetForTesting()
    }

    @Test
    fun languageManager_defaultsToSystemAndAppliesRussianLocale() {
        assertEquals(LanguageManager.LANGUAGE_SYSTEM, LanguageManager.getSelectedLanguage(app))
        assertSame(app, LanguageManager.applyLocale(app))

        LanguageManager.setSelectedLanguage(app, "ru")
        assertEquals("ru", LanguageManager.getSelectedLanguage(app))
        val localized = LanguageManager.applyLocale(app)
        assertEquals("ru", localized.resources.configuration.locales[0].language)
    }

    @Test
    fun themeManager_defaultsToSystemAndPersistsSelection() {
        val manager = ThemeManager(app)
        assertEquals("system", manager.getSelectedTheme())
        manager.setSelectedTheme("dark")
        assertEquals("dark", manager.getSelectedTheme())
        manager.setSelectedTheme("light")
        assertEquals("light", manager.getSelectedTheme())
    }

    @Test
    fun sleepTimer_startAddAndCancelClampAtMaxMinutes() {
        SoundManager.startSleepTimer(10, app)
        val initial = SoundManager.remainingTimeSeconds.value!!
        assertTrue("Expected ~600s, got $initial", initial in 595..600)

        SoundManager.addSleepTimerMinutes(15, app)
        val extended = SoundManager.remainingTimeSeconds.value!!
        assertTrue("Expected ~1440-1500s, got $extended", extended in 1435..1500)

        SoundManager.addSleepTimerMinutes(9999, app)
        val capped = SoundManager.remainingTimeSeconds.value!!
        assertTrue(
            "Expected capped at ${SleepTimerUtils.MAX_MINUTES * 60}s, got $capped",
            capped in (SleepTimerUtils.MAX_MINUTES * 60 - 5)..(SleepTimerUtils.MAX_MINUTES * 60)
        )

        SoundManager.cancelSleepTimer(notifyService = false)
        assertNull(SoundManager.remainingTimeSeconds.value)
    }
}
