package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {

    private val curves = mapOf(
        "EMPHASIZED_DECELERATE" to Motion.EMPHASIZED_DECELERATE,
        "EMPHASIZED_ACCELERATE" to Motion.EMPHASIZED_ACCELERATE,
        "STANDARD" to Motion.STANDARD,
        "STANDARD_DECELERATE" to Motion.STANDARD_DECELERATE
    )

    @Test
    fun cubicBezierEndpointsAndMonotonic() {
        curves.forEach { (name, curve) ->
            assertEquals("$name at 0", 0f, curve.getInterpolation(0f), 1e-6f)
            assertEquals("$name at 1", 1f, curve.getInterpolation(1f), 1e-6f)
            var previous = 0f
            for (i in 0..100) {
                val y = curve.getInterpolation(i / 100f)
                assertTrue("$name dropped at sample $i: $y < $previous", y >= previous - 1e-6f)
                previous = y
            }
        }
    }

    @Test
    fun inverseRoundTrips() {
        curves.forEach { (name, curve) ->
            for (step in 1..9) {
                val y = step / 10f
                val t = curve.inverse(y)
                assertEquals("$name at y=$y", y, curve.getInterpolation(t), 0.002f)
            }
        }
    }

    @Test
    fun emphasizedDecelerateIsFrontLoaded() {
        assertTrue(Motion.EMPHASIZED_DECELERATE.getInterpolation(0.25f) > 0.75f)
    }

    @Test
    fun motionDisabledMeansNoSpring() {
        assertFalse(shouldAnimate(enabled = false))
        assertTrue(shouldAnimate(enabled = true))
    }

    @Test
    fun selectorFadesFollowEffectOrStopWithMotionOff() {
        // XML selector fades run on the clock, not the animator scale, so the code sets them: EFFECT, or none at all.
        assertEquals(Motion.EFFECT.toInt(), selectorFadeDuration(enabled = true))
        assertEquals(0, selectorFadeDuration(enabled = false))
    }

    @Test
    fun staggerIsCappedAtEightItems() {
        assertEquals(0L, staggerDelay(index = 0, startDelay = 0, stagger = Motion.STAGGER))
        assertEquals(350L, staggerDelay(index = 7, startDelay = 0, stagger = Motion.STAGGER))
        // The ninth and later items arrive with the eighth instead of trailing on for seconds.
        assertEquals(350L, staggerDelay(index = 8, startDelay = 0, stagger = Motion.STAGGER))
        assertEquals(1350L, staggerDelay(index = 20, startDelay = 1000, stagger = Motion.STAGGER))
    }

    @Test
    fun tokensMatchThePlan() {
        assertEquals(100L, Motion.PRESS)
        assertEquals(150L, Motion.EFFECT)
        assertEquals(200L, Motion.EXIT)
        assertEquals(300L, Motion.ENTER)
        assertEquals(300L, Motion.SCREEN)
        assertEquals(900L, Motion.TRUNK)
        assertEquals(600L, Motion.COUNT)
        assertEquals(50L, Motion.STAGGER)
        assertEquals(Spring(800f, 0.6f), Motion.POP)
        assertEquals(Spring(700f, 0.9f), Motion.SETTLE)
        assertEquals(Spring(1400f, 0.9f), Motion.SLIDE)
        assertEquals(Spring(380f, 0.8f), Motion.EXPAND)
    }
}
