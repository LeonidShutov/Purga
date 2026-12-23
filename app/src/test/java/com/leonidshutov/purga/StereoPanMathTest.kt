package com.leonidshutov.purga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StereoPanMathTest {

    @Test
    fun computeGains_center_returnsFullUnityGains() {
        val (left, right) = StereoPanMath.computeGains(0f)
        assertEquals(1f, left, 0.0001f)
        assertEquals(1f, right, 0.0001f)
    }

    @Test
    fun computeGains_extremes_isolatesLeftOrRightChannel() {
        val (leftFull, rightFull) = StereoPanMath.computeGains(-1f)
        assertEquals(1f, leftFull, 0.0001f)
        assertEquals(0f, rightFull, 0.0001f)

        val (leftRight, rightRight) = StereoPanMath.computeGains(1f)
        assertEquals(0f, leftRight, 0.0001f)
        assertEquals(1f, rightRight, 0.0001f)
    }

    @Test
    fun computeGains_intermediateValues_areSymmetricAndBounded() {
        val (lNeg, rNeg) = StereoPanMath.computeGains(-0.5f)
        val (lPos, rPos) = StereoPanMath.computeGains(0.5f)

        assertTrue(lNeg > rNeg)
        assertTrue(rPos > lPos)
        assertEquals(lNeg, rPos, 0.0001f)
        assertEquals(rNeg, lPos, 0.0001f)
        assertEquals(1.0f, lNeg, 0.0001f)
        assertEquals(0.5412f, rNeg, 0.001f)
        assertTrue(lNeg in 0f..1f && rNeg in 0f..1f)
    }

    @Test
    fun computeGains_outOfRange_clampsToUnitBounds() {
        val (leftLow, rightLow) = StereoPanMath.computeGains(-2.5f)
        assertEquals(1f, leftLow, 0.0001f)
        assertEquals(0f, rightLow, 0.0001f)

        val (leftHigh, rightHigh) = StereoPanMath.computeGains(4.0f)
        assertEquals(0f, leftHigh, 0.0001f)
        assertEquals(1f, rightHigh, 0.0001f)
    }
}
