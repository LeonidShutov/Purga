package com.leonidshutov.purga

import android.app.Application
import android.content.Context
import android.media.AudioManager
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundManagerLogicTest {

    private lateinit var app: Application
    private lateinit var prefs: SoundPreferences

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        File(app.filesDir, "custom_sounds").deleteRecursively()
        SoundManager.resetForTesting()
        SoundManager.initialize(app)
        prefs = SoundPreferences(app)
    }

    @After
    fun tearDown() {
        SoundManager.resetForTesting()
        File(app.filesDir, "custom_sounds").deleteRecursively()
    }

    @Test
    fun initialize_loadsAllBuiltInCatalogEntries() {
        assertEquals(48, SoundManager.mediaPlayersMap.size)
        assertTrue(SoundManager.getButtonDataByKey("birds") != null)
        assertTrue(SoundManager.getButtonDataByKey("weather_winter") != null)
    }

    @Test
    fun importBackupJson_resetsOmittedVolumesAndPansAndUpdatesReactiveState() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        val rain = SoundManager.getButtonDataByKey("rain_roof")!!
        SoundManager.setVolume(birds, 0.3f, persist = true)
        SoundManager.setPan(birds, -0.7f, persist = true)
        SoundManager.setVolume(rain, 0.2f, persist = true)
        SoundManager.setPan(rain, 0.8f, persist = true)

        val backupJson = SavedMixCodec.encodeBackup(
            PurgaBackup(
                favorites = setOf("rain_roof"),
                volumes = mapOf("rain_roof" to 0.65f),
                pans = mapOf("rain_roof" to -0.2f),
                masterVolume = 0.75f,
                savedMixes = listOf(
                    SavedMix(
                        id = "mix_imported",
                        name = "Imported",
                        sounds = listOf(MixSoundState("rain_roof", 0.65f, -0.2f))
                    )
                )
            )
        )

        val result = SoundManager.importBackupJson(backupJson, app)
        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())

        // Omitted sound ("birds") must reset to default volume 1.0 / pan 0.0.
        assertEquals(1.0f, birds.volumeState.floatValue, 0.001f)
        assertEquals(0.0f, birds.panState.floatValue, 0.001f)
        assertFalse(birds.isFavorite.value)

        assertEquals(0.65f, rain.volumeState.floatValue, 0.001f)
        assertEquals(-0.2f, rain.panState.floatValue, 0.001f)
        assertTrue(rain.isFavorite.value)
        assertEquals(0.75f, SoundManager.masterVolume.value, 0.001f)
    }

    @Test
    fun importBackupJson_failsForInvalidOrOversizedJson() {
        assertTrue(SoundManager.importBackupJson("{broken", app).isFailure)
        val huge = "x".repeat(SavedMixCodec.MAX_BACKUP_BYTES + 10)
        assertTrue(SoundManager.importBackupJson(huge, app).isFailure)
    }

    @Test
    fun resetAllVolumes_updatesReactiveStateAndClearsPreferences() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        SoundManager.setVolume(birds, 0.4f, persist = true)
        SoundManager.setPan(birds, 0.6f, persist = true)
        SoundManager.setMasterVolume(0.5f, app)

        SoundManager.resetAllVolumes(app)

        assertEquals(1.0f, birds.volumeState.floatValue, 0.001f)
        assertEquals(0.0f, birds.panState.floatValue, 0.001f)
        assertEquals(1.0f, SoundManager.masterVolume.value, 0.001f)
        assertTrue(prefs.getSoundVolumes().isEmpty())
        assertTrue(prefs.getSoundPans().isEmpty())
    }

    @Test
    fun deleteCustomSound_clearsPlayingFavoritesAndSavedMixReferences() {
        val customDir = File(app.filesDir, "custom_sounds").apply { mkdirs() }
        val customId = "custom_test01"
        val customFile = File(customDir, "$customId.ogg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        val customEntry = CustomSoundEntry(customId, "My Track", customFile.name)
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit {
            putString("custom_sounds_json", CustomSoundCodec.encode(listOf(customEntry)))
        }
        prefs.saveFavorites(setOf(customId, "birds"))
        prefs.savePlayingSounds(setOf(customId, "birds"))
        prefs.saveSoundVolumes(mapOf(customId to 0.5f, "birds" to 0.8f))
        prefs.saveSoundPans(mapOf(customId to -0.3f))
        prefs.saveMixes(
            listOf(
                SavedMix("mix_only_custom", "Only Custom", listOf(MixSoundState(customId))),
                SavedMix("mix_mixed", "Mixed", listOf(MixSoundState(customId), MixSoundState("birds")))
            )
        )

        SoundManager.resetForTesting()
        SoundManager.initialize(app)

        val customData = SoundManager.getButtonDataByKey(customId)!!
        customData.isPlaying.value = true
        customData.lastPosition = 4500

        val deleted = SoundManager.deleteCustomSound(customId, app)
        assertTrue(deleted)
        assertNull(SoundManager.getButtonDataByKey(customId))
        assertFalse(customData.isPlaying.value)
        assertEquals(0, customData.lastPosition)
        assertFalse(customFile.exists())
        assertEquals(setOf("birds"), prefs.getFavorites())
        assertEquals(setOf("birds"), prefs.getPlayingSounds())
        assertFalse(prefs.getSoundVolumes().containsKey(customId))
        assertFalse(prefs.getSoundPans().containsKey(customId))

        // Mix containing only the deleted custom sound should be dropped; mixed mix keeps only "birds".
        assertEquals(1, SoundManager.savedMixes.size)
        assertEquals("mix_mixed", SoundManager.savedMixes[0].id)
        assertEquals(listOf("birds"), SoundManager.savedMixes[0].sounds.map { it.key })
        assertEquals(1, prefs.getSavedMixes().size)
    }

    @Test
    fun playFavorites_stopsNonFavoritesResetsPositionAndPersistsFavorites() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        val rain = SoundManager.getButtonDataByKey("rain_roof")!!
        SoundManager.toggleFavorite(birds, app)

        birds.isPlaying.value = true
        rain.isPlaying.value = true
        rain.lastPosition = 9876
        prefs.savePlayingSounds(setOf("birds", "rain_roof"))

        val started = SoundManager.playFavorites(app)
        assertTrue(started)
        assertTrue(birds.isPlaying.value)
        assertFalse(rain.isPlaying.value)
        assertEquals(0, rain.lastPosition)
        assertEquals(setOf("birds"), prefs.getPlayingSounds())
    }

    @Test
    fun onMixWithOtherAppsChanged_falsePausesWhenAudioFocusDenied() {
        val birds = SoundManager.getButtonDataByKey("birds")!!
        birds.isPlaying.value = true
        val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        shadowOf(audioManager).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)

        SoundManager.onMixWithOtherAppsChanged(mixEnabled = false, context = app)

        assertFalse(birds.isPlaying.value)
        assertFalse(SoundManager.isAnySoundPlaying())
    }

    @Test
    fun getAllMixes_containsOnlyValidCatalogKeys() {
        val mixes = SoundManager.getAllMixes(app)
        assertTrue(mixes.isNotEmpty())
        mixes.forEach { mix ->
            mix.sounds.forEach { sound ->
                assertTrue(
                    "Mix ${mix.id} references unknown sound key ${sound.key}",
                    SoundManager.getButtonDataByKey(sound.key) != null
                )
            }
        }
    }

    @Test
    fun buttonData_volumeAndPanPropertiesDelegateToComposeState() {
        val data = ButtonData(
            key = "test",
            fileName = "test",
            label = "Test",
            volumeState = mutableFloatStateOf(0.5f),
            panState = mutableFloatStateOf(-0.2f),
            isFavorite = mutableStateOf(false)
        )
        data.volume = 0.9f
        data.pan = 0.4f
        assertEquals(0.9f, data.volumeState.floatValue, 0.001f)
        assertEquals(0.4f, data.panState.floatValue, 0.001f)
    }
}
