package com.leonidshutov.purga

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundPreferencesTest {

    private lateinit var context: Context
    private lateinit var prefs: SoundPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        prefs = SoundPreferences(context)
    }

    @Test
    fun roundTripsSetsVolumesPansMixesAndSettings() {
        prefs.savePlayingSounds(setOf("birds", "rain_roof", ""))
        assertEquals(setOf("birds", "rain_roof"), prefs.getPlayingSounds())

        prefs.saveFavorites(setOf("forest_night", "   "))
        assertEquals(setOf("forest_night"), prefs.getFavorites())

        prefs.saveSoundVolumes(mapOf("birds" to 0.5f, "loud" to 2f, "quiet" to -1f))
        val vols = prefs.getSoundVolumes()
        assertEquals(0.5f, vols["birds"]!!, 0.001f)
        assertEquals(1f, vols["loud"]!!, 0.001f)
        assertEquals(0f, vols["quiet"]!!, 0.001f)

        prefs.saveSoundPans(mapOf("birds" to -0.4f, "left" to -5f, "right" to 5f))
        val pans = prefs.getSoundPans()
        assertEquals(-0.4f, pans["birds"]!!, 0.001f)
        assertEquals(-1f, pans["left"]!!, 0.001f)
        assertEquals(1f, pans["right"]!!, 0.001f)

        prefs.setMasterVolume(2.5f)
        assertEquals(1f, prefs.getMasterVolume(), 0.001f)
        prefs.setFadeDurationSeconds(999)
        assertEquals(120, prefs.getFadeDurationSeconds())
        prefs.setLastCustomTimerMinutes(5000)
        assertEquals(SleepTimerUtils.MAX_MINUTES, prefs.getLastCustomTimerMinutes())
        prefs.setLastCustomTimerMinutes(0)
        assertEquals(SleepTimerUtils.MIN_MINUTES, prefs.getLastCustomTimerMinutes())

        prefs.setMixWithOtherApps(true)
        assertTrue(prefs.getMixWithOtherApps())
        prefs.setAutoResumeOnLaunch(true)
        assertTrue(prefs.getAutoResumeOnLaunch())
        prefs.setKeepScreenOn(true)
        assertTrue(prefs.getKeepScreenOn())
        prefs.setPlayInBackground(false)
        assertEquals(false, prefs.getPlayInBackground())
    }

    @Test
    fun corruptAndNonFiniteJsonEntriesAreSafelyIgnored() {
        val rawPrefs = context.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE)
        rawPrefs.edit {
            putString("sound_volumes_json", """{"birds":0.6,"str":"bad","flag":false}""")
            putString("sound_pans_json", """{corrupt""")
        }

        val vols = prefs.getSoundVolumes()
        assertEquals(0.6f, vols["birds"]!!, 0.001f)
        assertNull(vols["str"])
        assertNull(vols["flag"])
        assertTrue(prefs.getSoundPans().isEmpty())

        rawPrefs.edit { putString("sound_volumes_json", """{"birds":0.6,"inf":1e309}""") }
        assertTrue(prefs.getSoundVolumes().isEmpty())

        prefs.resetSoundVolumes()
        assertTrue(prefs.getSoundVolumes().isEmpty())
        prefs.resetSoundPans()
        assertTrue(prefs.getSoundPans().isEmpty())
    }
}
