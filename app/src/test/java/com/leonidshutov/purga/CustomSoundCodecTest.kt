package com.leonidshutov.purga

import org.junit.Assert.assertEquals
import org.junit.Test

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
        assertEquals("m4a", CustomSoundCodec.resolveExtension("track", "audio/x-m4a"))
        assertEquals("wav", CustomSoundCodec.resolveExtension("track", "audio/wav"))
        assertEquals("mp3", CustomSoundCodec.resolveExtension("unknown", null))
    }
}
