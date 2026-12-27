package com.leonidshutov.purga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedMixCodecTest {

    @Test
    fun encodeAndDecodeMixes_roundTripsUserMixesAndSkipsBuiltIn() {
        val mixes = listOf(
            SavedMix(
                id = "mix_1",
                name = "Rainy Cabin",
                sounds = listOf(
                    MixSoundState("rain_roof", volume = 0.75f, pan = -0.25f),
                    MixSoundState("ambience_fireplace", volume = 0.6f, pan = 0.3f)
                ),
                isBuiltIn = false
            ),
            SavedMix(
                id = "preset_ignore",
                name = "Built In",
                sounds = listOf(MixSoundState("birds")),
                isBuiltIn = true
            )
        )

        val encoded = SavedMixCodec.encodeMixes(mixes)
        val decoded = SavedMixCodec.decodeMixes(encoded)

        assertEquals(1, decoded.size)
        assertEquals("mix_1", decoded[0].id)
        assertEquals("Rainy Cabin", decoded[0].name)
        assertEquals(2, decoded[0].sounds.size)
        assertEquals("rain_roof", decoded[0].sounds[0].key)
        assertEquals(0.75f, decoded[0].sounds[0].volume, 0.001f)
        assertEquals(-0.25f, decoded[0].sounds[0].pan, 0.001f)
    }

    @Test
    fun decodeMixes_clampsOutOfRangeAndHandlesNonFiniteOrInvalidEntries() {
        val json = """
            [
              {
                "id": "mix_clamp",
                "name": "  Clamped  ",
                "sounds": [
                  {"key": "birds", "volume": 2.5, "pan": -3.0},
                  {"key": "rain_roof", "volume": -0.5, "pan": 1.8},
                  {"key": "   ", "volume": 0.5, "pan": 0.0},
                  {"key": "noise_pink", "volume": "not-a-number", "pan": "bad"}
                ]
              },
              {"id": "", "name": "No ID", "sounds": [{"key": "birds"}]},
              {"id": "mix_empty", "name": "Empty", "sounds": []},
              {"id": "mix_blank", "name": "   ", "sounds": [{"key": "birds"}]}
            ]
        """.trimIndent()

        val decoded = SavedMixCodec.decodeMixes(json)
        assertEquals(1, decoded.size)
        val mix = decoded[0]
        assertEquals("Clamped", mix.name)
        assertEquals(3, mix.sounds.size)
        assertEquals(1f, mix.sounds[0].volume, 0.001f)
        assertEquals(-1f, mix.sounds[0].pan, 0.001f)
        assertEquals(0f, mix.sounds[1].volume, 0.001f)
        assertEquals(1f, mix.sounds[1].pan, 0.001f)
        assertEquals(1f, mix.sounds[2].volume, 0.001f)
        assertEquals(0f, mix.sounds[2].pan, 0.001f)
    }

    @Test
    fun decodeMixes_returnsEmptyForBlankOrCorruptJson() {
        assertTrue(SavedMixCodec.decodeMixes(null).isEmpty())
        assertTrue(SavedMixCodec.decodeMixes("   ").isEmpty())
        assertTrue(SavedMixCodec.decodeMixes("{not valid").isEmpty())
    }

    @Test
    fun encodeAndDecodeBackup_roundTripsAllFields() {
        val backup = PurgaBackup(
            favorites = setOf("birds", "rain_tent"),
            volumes = mapOf("birds" to 0.4f, "rain_tent" to 0.9f),
            pans = mapOf("birds" to -0.5f),
            masterVolume = 0.8f,
            savedMixes = listOf(
                SavedMix(
                    id = "mix_a",
                    name = "Evening",
                    sounds = listOf(MixSoundState("birds", 0.4f, -0.5f))
                )
            )
        )

        val encoded = SavedMixCodec.encodeBackup(backup)
        val decoded = SavedMixCodec.decodeBackup(encoded)

        assertNotNull(decoded)
        decoded!!
        assertEquals(setOf("birds", "rain_tent"), decoded.favorites)
        assertEquals(0.4f, decoded.volumes["birds"]!!, 0.001f)
        assertEquals(0.9f, decoded.volumes["rain_tent"]!!, 0.001f)
        assertEquals(-0.5f, decoded.pans["birds"]!!, 0.001f)
        assertEquals(0.8f, decoded.masterVolume, 0.001f)
        assertEquals(1, decoded.savedMixes.size)
        assertEquals("mix_a", decoded.savedMixes[0].id)
    }

    @Test
    fun decodeBackup_rejectsOversizedAndCorruptPayloadsAndNonFiniteNumbers() {
        val oversized = "a".repeat(SavedMixCodec.MAX_BACKUP_BYTES + 1)
        assertNull(SavedMixCodec.decodeBackup(oversized))
        assertNull(SavedMixCodec.decodeBackup(null))
        assertNull(SavedMixCodec.decodeBackup("not-json"))

        val withWeirdValues = """
            {
              "masterVolume": 5.0,
              "favorites": ["birds", "", "  "],
              "volumes": {"birds": 0.3, "bad": "oops", "bool": true},
              "pans": {"birds": -2.0, "bad": "nope"},
              "savedMixes": []
            }
        """.trimIndent()
        val decoded = SavedMixCodec.decodeBackup(withWeirdValues)
        assertNotNull(decoded)
        decoded!!
        assertEquals(1f, decoded.masterVolume, 0.001f)
        assertEquals(setOf("birds"), decoded.favorites)
        assertEquals(0.3f, decoded.volumes["birds"]!!, 0.001f)
        assertNull(decoded.volumes["bad"])
        assertNull(decoded.volumes["bool"])
        assertEquals(-1f, decoded.pans["birds"]!!, 0.001f)
        assertNull(decoded.pans["bad"])

        // Android's org.json rejects IEEE overflow literals (1e309) at parse time; ensure graceful null return.
        assertNull(SavedMixCodec.decodeBackup("""{"volumes":{"huge":1e309}}"""))
    }
}
