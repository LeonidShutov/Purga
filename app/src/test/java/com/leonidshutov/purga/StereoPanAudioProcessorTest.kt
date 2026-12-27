package com.leonidshutov.purga

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

@UnstableApi
class StereoPanAudioProcessorTest {

    @Test
    fun configure_acceptsMonoAndStereoPcm16AndOutputsStereo() {
        val processor = StereoPanAudioProcessor()

        val monoOut = processor.configure(AudioFormat(48000, 1, C.ENCODING_PCM_16BIT))
        assertEquals(AudioFormat(48000, 2, C.ENCODING_PCM_16BIT), monoOut)

        val stereoOut = processor.configure(AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
        assertEquals(AudioFormat(44100, 2, C.ENCODING_PCM_16BIT), stereoOut)
    }

    @Test
    fun configure_returnsNotSetForMultichannelOrUnsupportedEncoding() {
        val processor = StereoPanAudioProcessor()

        assertEquals(AudioFormat.NOT_SET, processor.configure(AudioFormat(48000, 6, C.ENCODING_PCM_16BIT)))
        assertEquals(AudioFormat.NOT_SET, processor.configure(AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT)))
    }

    @Test
    fun queueInput_centerStereoPassesSamplesThroughUnchanged() {
        val processor = StereoPanAudioProcessor()
        processor.setPan(0f)
        processor.configure(AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val input = pcmBuffer(1000, -2000, 3000, -4000)
        processor.queueInput(input)
        val out = processor.output

        assertEquals(4, out.remaining() / 2)
        assertEquals(1000.toShort(), out.short)
        assertEquals((-2000).toShort(), out.short)
        assertEquals(3000.toShort(), out.short)
        assertEquals((-4000).toShort(), out.short)
    }

    @Test
    fun queueInput_fullLeftAndRightPanAttenuateOppositeChannel() {
        val processor = StereoPanAudioProcessor()
        processor.configure(AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))

        processor.setPan(-1f)
        processor.flush()
        processor.queueInput(pcmBuffer(10000, 10000))
        val leftOut = processor.output
        val leftL = leftOut.short
        val leftR = leftOut.short
        assertTrue("Expected left sample near 10000, got $leftL", abs(leftL - 10000) <= 2)
        assertEquals(0.toShort(), leftR)

        processor.setPan(1f)
        processor.flush()
        processor.queueInput(pcmBuffer(10000, 10000))
        val rightOut = processor.output
        val rightL = rightOut.short
        val rightR = rightOut.short
        assertEquals(0.toShort(), rightL)
        assertTrue("Expected right sample near 10000, got $rightR", abs(rightR - 10000) <= 2)
    }

    @Test
    fun queueInput_monoInputIsDuplicatedToStereoWithPanApplied() {
        val processor = StereoPanAudioProcessor()
        processor.setPan(-1f)
        processor.configure(AudioFormat(48000, 1, C.ENCODING_PCM_16BIT))
        processor.flush()

        processor.queueInput(pcmBuffer(5000, -5000))
        val out = processor.output
        assertEquals(4, out.remaining() / 2)
        assertTrue(abs(out.short - 5000) <= 2)
        assertEquals(0.toShort(), out.short)
        assertTrue(abs(out.short + 5000) <= 2)
        assertEquals(0.toShort(), out.short)
    }

    private fun pcmBuffer(vararg samples: Short): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 2)
            .order(ByteOrder.nativeOrder())
            .apply {
                samples.forEach { putShort(it) }
                flip()
            }

    private fun pcmBuffer(vararg samples: Int): ByteBuffer =
        pcmBuffer(*samples.map { it.toShort() }.toShortArray())
}
