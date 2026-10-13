package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteGeometryTest {

    private val stops = listOf(
        Stop(position = 1, centerY = 100f, strength = Strength.ORIGIN),
        Stop(position = 2, centerY = 220f, strength = Strength.TOP),
        Stop(position = 3, centerY = 400f, strength = Strength.STRONG),
        Stop(position = 4, centerY = 520f, strength = Strength.WEAK),
        Stop(position = 5, centerY = 640f, strength = Strength.WEAK)
    )

    @Test
    fun tipMovesFromOriginToEnd() {
        assertEquals(100f, RouteGeometry.tipY(100f, 640f, 0f), 1e-4f)
        assertEquals(370f, RouteGeometry.tipY(100f, 640f, 0.5f), 1e-4f)
        assertEquals(640f, RouteGeometry.tipY(100f, 640f, 1f), 1e-4f)
        // Springs and curves can overshoot; the tip never leaves the route.
        assertEquals(100f, RouteGeometry.tipY(100f, 640f, -0.2f), 1e-4f)
        assertEquals(640f, RouteGeometry.tipY(100f, 640f, 1.3f), 1e-4f)
    }

    @Test
    fun stopReachedExactlyOnceAcrossFrames() {
        val reached = mutableListOf<Int>()
        var previousTip = Float.NEGATIVE_INFINITY
        for (frame in 1..60) {
            // The same curve the reveal uses, so uneven frame gaps are covered too.
            val progress = Motion.EMPHASIZED_DECELERATE.getInterpolation(frame / 60f)
            val tip = RouteGeometry.tipY(100f, 640f, progress)
            reached += RouteGeometry.newlyReached(previousTip, tip, stops)
            previousTip = tip
        }
        assertEquals(listOf(1, 2, 3, 4, 5), reached)
    }

    @Test
    fun stopsReachedInOrder() {
        // One long frame crosses three stops; they still come back top to bottom.
        val shuffled = listOf(stops[3], stops[1], stops[2])
        assertEquals(listOf(2, 3, 4), RouteGeometry.newlyReached(150f, 560f, shuffled))
    }

    @Test
    fun stopOnTheTipCountsOnceNotTwice() {
        assertEquals(listOf(2), RouteGeometry.newlyReached(200f, 220f, stops))
        assertEquals(emptyList<Int>(), RouteGeometry.newlyReached(220f, 230f, stops))
    }

    @Test
    fun strengthThresholdAt15() {
        assertEquals(Strength.WEAK, RouteGeometry.strengthFor(14, isTop = false))
        assertEquals(Strength.STRONG, RouteGeometry.strengthFor(15, isTop = false))
        assertEquals(Strength.STRONG, RouteGeometry.strengthFor(60, isTop = false))
        // The closest match is the top stop even when its score is low.
        assertEquals(Strength.TOP, RouteGeometry.strengthFor(9, isTop = true))
    }

    @Test
    fun tipLandsExactlyOnTheEndWithAwkwardFloats() {
        // Pairs where originY + (endY - originY) * 1 rounds one float step away from endY.
        val pairs = listOf(98.37927f to 2734.5432f, 382.74573f to 2594.5378f, 352.62213f to 1929.9772f, 68.12262f to 1926.6154f)
        pairs.forEach { (origin, end) ->
            assertEquals("end for $origin..$end", end, RouteGeometry.tipY(origin, end, 1f), 0f)
            assertEquals("origin for $origin..$end", origin, RouteGeometry.tipY(origin, end, 0f), 0f)
            val last = Stop(9, end, Strength.WEAK)
            assertEquals(listOf(9), RouteGeometry.newlyReached(Float.NEGATIVE_INFINITY, RouteGeometry.tipY(origin, end, 1f), listOf(last)))
        }
    }

    @Test
    fun reachSurvivesGeometryChangingBetweenFrames() {
        val tracker = ReachTracker()
        val reported = mutableListOf<Int>()
        // Frame 1: the route as laid out at first.
        reported += tracker.reach(150f, stops)
        // Frame 2: the user scrolls 120 px up mid-reveal, so every centre moves up and the tip jumps past two stops.
        val scrolled = stops.map { it.copy(centerY = it.centerY - 120f) }
        reported += tracker.reach(300f, scrolled)
        // Frame 3: no rows are laid out for a frame.
        reported += tracker.reach(350f, emptyList())
        // Frame 4: scrolled back down; stops already passed must not come round again.
        reported += tracker.reach(420f, stops)
        // Frame 5: the end of the route arrives in one step.
        reported += tracker.reach(640f, stops)
        assertEquals(listOf(1, 2, 3, 4, 5), reported)
    }

    @Test
    fun skippedStopsAreReportedLateInOrder() {
        val tracker = ReachTracker()
        assertEquals(listOf(1), tracker.reach(100f, stops.take(1)))
        // The other stops only appear once the tip is already past them all.
        assertEquals(listOf(2, 3, 4, 5), tracker.reach(700f, stops.shuffled(java.util.Random(3))))
        assertTrue(tracker.isReported(5))
    }

    @Test
    fun resetStartsAFreshReveal() {
        val tracker = ReachTracker()
        tracker.reach(700f, stops)
        tracker.reset()
        assertEquals(listOf(1, 2), tracker.reach(220f, stops))
    }
}
