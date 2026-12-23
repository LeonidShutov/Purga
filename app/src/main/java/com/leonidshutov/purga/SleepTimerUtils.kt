package com.leonidshutov.purga

import java.util.Locale

internal object SleepTimerUtils {
    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 24 * 60 // 24 hours

    /**
     * Parses a custom timer duration input string and validates it is within [MIN_MINUTES]..[MAX_MINUTES].
     * Returns null for blank, non-numeric, or out-of-range values.
     */
    fun parseCustomMinutes(input: String): Int? {
        val trimmed = input.trim()
        val parsed = trimmed.toIntOrNull() ?: return null
        return parsed.takeIf { it in MIN_MINUTES..MAX_MINUTES }
    }

    /**
     * Computes duration in milliseconds using Long arithmetic to avoid Int overflow.
     */
    fun minutesToDurationMs(minutes: Int): Long {
        val clamped = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
        return clamped.toLong() * 60_000L
    }

    /**
     * Computes remaining whole seconds (rounded up) from an elapsedRealtime end timestamp.
     */
    fun computeRemainingSeconds(endTimeElapsedMs: Long, nowElapsedMs: Long): Int {
        val remainingMs = endTimeElapsedMs - nowElapsedMs
        if (remainingMs <= 0L) return 0
        return ((remainingMs + 999L) / 1000L).toInt()
    }

    /**
     * Returns a linear fade-out multiplier in 0f..1f for the final [fadeDurationMs] of a sleep timer.
     */
    fun computeFadeMultiplier(remainingMs: Long, fadeDurationMs: Long): Float {
        if (fadeDurationMs <= 0L || remainingMs >= fadeDurationMs) return 1f
        if (remainingMs <= 0L) return 0f
        return (remainingMs.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Formats seconds as H:MM:SS when >= 1 hour, otherwise MM:SS.
     */
    fun formatRemainingTime(totalSeconds: Int, locale: Locale = Locale.getDefault()): String {
        val safeSeconds = totalSeconds.coerceAtLeast(0)
        val hours = safeSeconds / 3600
        val minutes = (safeSeconds % 3600) / 60
        val seconds = safeSeconds % 60
        return if (hours > 0) {
            String.format(locale, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(locale, "%02d:%02d", minutes, seconds)
        }
    }
}
