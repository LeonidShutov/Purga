package com.leonidshutov.purga

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal object StereoPanMath {
    /**
     * Computes left/right stereo balance gains for [pan] in -1f (full left) .. 0f (center) .. +1f (full right).
     * Normalized so center (0f) produces (1f, 1f) without clipping or reducing volume by 3 dB;
     * the dominant channel stays clamped at 1f while the opposite channel attenuates along a sine curve.
     */
    fun computeGains(pan: Float): Pair<Float, Float> {
        val clamped = pan.coerceIn(-1f, 1f)
        if (clamped == 0f) return 1f to 1f
        val angle = (clamped + 1f) * (Math.PI / 4.0) // 0 .. PI/2
        val norm = sqrt(2.0)
        val left = (cos(angle) * norm).toFloat().coerceIn(0f, 1f)
        val right = (sin(angle) * norm).toFloat().coerceIn(0f, 1f)
        return left to right
    }
}

/**
 * Lightweight 16-bit PCM stereo panning processor for ExoPlayer.
 * Passes audio straight through untouched when centered (pan == 0f).
 */
@UnstableApi
internal class StereoPanAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var pan: Float = 0f

    fun setPan(newPan: Float) {
        pan = newPan.coerceIn(-1f, 1f)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioFormat.NOT_SET
        }
        return when (inputAudioFormat.channelCount) {
            1, 2 -> AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
            else -> throw UnhandledAudioFormatException(inputAudioFormat)
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val (leftGain, rightGain) = StereoPanMath.computeGains(pan)
        val channels = inputAudioFormat.channelCount
        val frameCount = remaining / (channels * 2)
        val outBytes = frameCount * 4
        val outputBuffer = replaceOutputBuffer(outBytes)

        if (channels == 2 && leftGain == 1f && rightGain == 1f) {
            outputBuffer.put(inputBuffer)
        } else if (channels == 2) {
            for (i in 0 until frameCount) {
                val leftSample = inputBuffer.short
                val rightSample = inputBuffer.short
                outputBuffer.putShort((leftSample * leftGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                outputBuffer.putShort((rightSample * rightGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            }
        } else {
            // Mono input duplicated to stereo with L/R pan gains applied
            for (i in 0 until frameCount) {
                val sample = inputBuffer.short
                outputBuffer.putShort((sample * leftGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                outputBuffer.putShort((sample * rightGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            }
        }

        outputBuffer.flip()
    }
}
