package com.leonidshutov.purga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class SleepTimerUtilsTest {

    @Test
    fun parseCustomMinutes_validValues_returnsParsedInt() {
        assertEquals(1, SleepTimerUtils.parseCustomMinutes("1"))
        assertEquals(45, SleepTimerUtils.parseCustomMinutes(" 45 "))
        assertEquals(SleepTimerUtils.MAX_MINUTES, SleepTimerUtils.parseCustomMinutes("1440"))
    }

    @Test
    fun parseCustomMinutes_invalidOrOverflowValues_returnsNull() {
        assertNull(SleepTimerUtils.parseCustomMinutes(""))
        assertNull(SleepTimerUtils.parseCustomMinutes("   "))
        assertNull(SleepTimerUtils.parseCustomMinutes("0"))
        assertNull(SleepTimerUtils.parseCustomMinutes("-10"))
        assertNull(SleepTimerUtils.parseCustomMinutes("1441"))
        assertNull(SleepTimerUtils.parseCustomMinutes("40000000"))
        assertNull(SleepTimerUtils.parseCustomMinutes("9999999999999999"))
        assertNull(SleepTimerUtils.parseCustomMinutes("abc"))
    }

    @Test
    fun minutesToDurationMs_clampsAndAvoidsOverflow() {
        assertEquals(60_000L, SleepTimerUtils.minutesToDurationMs(0))
        assertEquals(60_000L, SleepTimerUtils.minutesToDurationMs(-5))
        assertEquals(10 * 60_000L, SleepTimerUtils.minutesToDurationMs(10))
        assertEquals(1440L * 60_000L, SleepTimerUtils.minutesToDurationMs(Int.MAX_VALUE))
    }

    @Test
    fun computeRemainingSeconds_roundsUpAndNeverNegative() {
        assertEquals(0, SleepTimerUtils.computeRemainingSeconds(10_000L, 10_000L))
        assertEquals(0, SleepTimerUtils.computeRemainingSeconds(10_000L, 12_000L))
        assertEquals(1, SleepTimerUtils.computeRemainingSeconds(10_001L, 10_000L))
        assertEquals(2, SleepTimerUtils.computeRemainingSeconds(11_500L, 10_000L))
        assertEquals(60, SleepTimerUtils.computeRemainingSeconds(70_000L, 10_000L))
    }

    @Test
    fun computeFadeMultiplier_handlesBoundariesAndDisabled() {
        assertEquals(1f, SleepTimerUtils.computeFadeMultiplier(1_000L, 0L), 0.0001f)
        assertEquals(1f, SleepTimerUtils.computeFadeMultiplier(30_000L, 15_000L), 0.0001f)
        assertEquals(1f, SleepTimerUtils.computeFadeMultiplier(15_000L, 15_000L), 0.0001f)
        assertEquals(0.5f, SleepTimerUtils.computeFadeMultiplier(7_500L, 15_000L), 0.0001f)
        assertEquals(0f, SleepTimerUtils.computeFadeMultiplier(0L, 15_000L), 0.0001f)
        assertEquals(0f, SleepTimerUtils.computeFadeMultiplier(-100L, 15_000L), 0.0001f)
    }

    @Test
    fun formatRemainingTime_formatsUnderAndOverOneHour() {
        assertEquals("00:00", SleepTimerUtils.formatRemainingTime(0, Locale.US))
        assertEquals("00:00", SleepTimerUtils.formatRemainingTime(-5, Locale.US))
        assertEquals("09:05", SleepTimerUtils.formatRemainingTime(545, Locale.US))
        assertEquals("59:59", SleepTimerUtils.formatRemainingTime(3599, Locale.US))
        assertEquals("1:00:00", SleepTimerUtils.formatRemainingTime(3600, Locale.US))
        assertEquals("3:00:00", SleepTimerUtils.formatRemainingTime(10800, Locale.US))
        assertEquals("2:05:09", SleepTimerUtils.formatRemainingTime(7509, Locale.US))
    }
}
