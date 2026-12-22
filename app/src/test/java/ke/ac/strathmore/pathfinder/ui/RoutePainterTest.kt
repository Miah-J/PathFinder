package ke.ac.strathmore.pathfinder.ui

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The stop geometry RoutePainter draws, without a canvas. */
class RoutePainterTest {

    private val cx = 50f
    private val cy = 80f
    private val r = 10f

    private fun bounds(o: StopOutline): FloatArray = when (o) {
        is StopOutline.Circle -> floatArrayOf(o.cx - o.r, o.cy - o.r, o.cx + o.r, o.cy + o.r)
        is StopOutline.RoundRect -> floatArrayOf(o.left, o.top, o.right, o.bottom)
        is StopOutline.Polygon -> {
            val xs = o.points.filterIndexed { i, _ -> i % 2 == 0 }
            val ys = o.points.filterIndexed { i, _ -> i % 2 == 1 }
            floatArrayOf(xs.min(), ys.min(), xs.max(), ys.max())
        }
    }

    @Test
    fun circleIsTheRadiusItself() {
        assertEquals(StopOutline.Circle(cx, cy, r), StopGeometry.outline(StopShape.CIRCLE, cx, cy, r))
    }

    @Test
    fun diamondReachesFurtherSoItReadsTheSameSize() {
        val o = StopGeometry.outline(StopShape.DIAMOND, cx, cy, r) as StopOutline.Polygon
        assertEquals(8, o.points.size)
        val b = bounds(o)
        assertEquals(cx - 12.8f, b[0], 1e-4f)
        assertEquals(cy - 12.8f, b[1], 1e-4f)
        assertEquals(cx + 12.8f, b[2], 1e-4f)
        assertEquals(cy + 12.8f, b[3], 1e-4f)
    }

    @Test
    fun hexagonHasSixCornersOnItsCircle() {
        val o = StopGeometry.outline(StopShape.HEXAGON, cx, cy, r) as StopOutline.Polygon
        assertEquals(12, o.points.size)
        for (i in 0 until 6) assertEquals(11f, hypot(o.points[2 * i] - cx, o.points[2 * i + 1] - cy), 1e-3f)
        // Pointing up: the first corner is straight above the centre.
        assertEquals(cx, o.points[0], 1e-3f)
        assertEquals(cy - 11f, o.points[1], 1e-3f)
    }

    @Test
    fun trianglePointsUpAndSitsOpticallyCentred() {
        val o = StopGeometry.outline(StopShape.TRIANGLE, cx, cy, r) as StopOutline.Polygon
        assertEquals(6, o.points.size)
        assertEquals(cx, o.points[0], 1e-3f)
        val centreY = cy + 1.8f
        for (i in 0 until 3) assertEquals(13.2f, hypot(o.points[2 * i] - cx, o.points[2 * i + 1] - centreY), 1e-3f)
        // The two lower corners are level and mirror each other.
        assertEquals(o.points[3], o.points[5], 1e-3f)
        assertEquals(cx - o.points[4], o.points[2] - cx, 1e-3f)
    }

    @Test
    fun roundedSquareIsTheSquareWithRounderCorners() {
        val square = StopGeometry.outline(StopShape.SQUARE, cx, cy, r) as StopOutline.RoundRect
        val rounded = StopGeometry.outline(StopShape.ROUNDED_SQUARE, cx, cy, r) as StopOutline.RoundRect
        assertEquals(floatArrayOf(cx - 9f, cy - 9f, cx + 9f, cy + 9f).toList(), bounds(square).toList())
        assertEquals(bounds(square).toList(), bounds(rounded).toList())
        assertEquals(1.2f, square.radius, 1e-4f)
        assertEquals(4.5f, rounded.radius, 1e-4f)
    }

    @Test
    fun capsuleIsTallerThanWideWithRoundEnds() {
        val o = StopGeometry.outline(StopShape.CAPSULE, cx, cy, r) as StopOutline.RoundRect
        assertEquals(11.5f, o.right - o.left, 1e-4f)
        assertEquals(21f, o.bottom - o.top, 1e-4f)
        assertEquals((o.right - o.left) / 2f, o.radius, 1e-4f)
    }

    @Test
    fun everyShapeIsCentredAndStaysNearItsCircle() {
        for (shape in StopShape.entries) {
            val b = bounds(StopGeometry.outline(shape, cx, cy, r))
            val w = b[2] - b[0]
            val h = b[3] - b[1]
            assertTrue("$shape width $w", w in 11f..27f)
            assertTrue("$shape height $h", h in 17f..27f)
            assertTrue("$shape off centre horizontally", abs((b[0] + b[2]) / 2f - cx) < 1e-3f)
            assertTrue("$shape off centre vertically", abs((b[1] + b[3]) / 2f - cy) < 0.2f * r)
        }
    }

    @Test
    fun outlinesScaleWithTheRadius() {
        for (shape in StopShape.entries) {
            val small = bounds(StopGeometry.outline(shape, 0f, 0f, 5f))
            val big = bounds(StopGeometry.outline(shape, 0f, 0f, 10f))
            for (i in 0 until 4) assertEquals("$shape", small[i] * 2f, big[i], 1e-3f)
        }
    }
}
