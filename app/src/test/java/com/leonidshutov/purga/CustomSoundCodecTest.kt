package com.leonidshutov.purga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CustomSoundCodecTest {

    @Test
    fun sanitizeDisplayName_cleansPathExtensionAndUnderscores() {
        assertEquals("rain on roof", CustomSoundCodec.sanitizeDisplayName("content://doc/rain_on_roof.mp3"))
        assertEquals("Ocean Waves", CustomSoundCodec.sanitizeDisplayName("Ocean Waves.wav"))
        assertEquals("Custom Sound", CustomSoundCodec.sanitizeDisplayName(null))
        assertEquals("Custom Sound", CustomSoundCodec.sanitizeDisplayName("   "))
    }

    @Test
    fun resolveExtension_prefersValidFileExtensionThenMime() {
        assertEquals("mp3", CustomSoundCodec.resolveExtension("wind.MP3", null))
        assertEquals("ogg", CustomSoundCodec.resolveExtension("forest.ogg", "audio/mpeg"))
        assertEquals("opus", CustomSoundCodec.resolveExtension("stream.opus", null))
        assertEquals("m4a", CustomSoundCodec.resolveExtension("track", "audio/x-m4a"))
        assertEquals("opus", CustomSoundCodec.resolveExtension("track", "audio/opus"))
        assertEquals("wav", CustomSoundCodec.resolveExtension("track", "audio/wav"))
        assertEquals("mp3", CustomSoundCodec.resolveExtension("unknown", null))
    }

    @Test
    fun isSafeFileName_rejectsTraversalAndBlankNames() {
        assertTrue(CustomSoundCodec.isSafeFileName("custom_abc123.ogg"))
        assertFalse(CustomSoundCodec.isSafeFileName(""))
        assertFalse(CustomSoundCodec.isSafeFileName("   "))
        assertFalse(CustomSoundCodec.isSafeFileName("../secret.ogg"))
        assertFalse(CustomSoundCodec.isSafeFileName("sub/file.ogg"))
        assertFalse(CustomSoundCodec.isSafeFileName("sub\\file.ogg"))
        assertFalse(CustomSoundCodec.isSafeFileName("a..b.ogg"))
    }

    @Test
    fun isSupportedAudio_checksMimeAndExtension() {
        assertTrue(CustomSoundCodec.isSupportedAudio("track.mp3", "audio/mpeg"))
        assertTrue(CustomSoundCodec.isSupportedAudio("track", "application/ogg"))
        assertTrue(CustomSoundCodec.isSupportedAudio("track.opus", "application/octet-stream"))
        assertTrue(CustomSoundCodec.isSupportedAudio("track.flac", null))
        assertFalse(CustomSoundCodec.isSupportedAudio("notes.txt", "text/plain"))
        assertFalse(CustomSoundCodec.isSupportedAudio("fake.mp3", "image/png"))
        assertFalse(CustomSoundCodec.isSupportedAudio("archive.zip", "application/octet-stream"))
        assertFalse(CustomSoundCodec.isSupportedAudio("noext", null))
    }

    @Test
    fun encodeAndDecode_roundTripsValidAndDropsUnsafeEntries() {
        val entries = listOf(
            CustomSoundEntry("custom_1", "Porch Rain", "custom_1.ogg"),
            CustomSoundEntry("custom_bad", "Traversal", "../evil.ogg")
        )
        val decoded = CustomSoundCodec.decode(CustomSoundCodec.encode(entries))
        assertEquals(1, decoded.size)
        assertEquals("custom_1", decoded[0].id)
        assertEquals("Porch Rain", decoded[0].displayName)
        assertEquals("custom_1.ogg", decoded[0].storedFileName)
    }
}
