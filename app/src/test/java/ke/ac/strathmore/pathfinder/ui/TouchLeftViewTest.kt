package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchLeftViewTest {

    private val width = 120
    private val height = 48
    private val slop = 8f

    @Test
    fun fingerOnTheButtonIsInside() {
        assertFalse(touchLeftView(0f, 0f, width, height, slop))
        assertFalse(touchLeftView(60f, 24f, width, height, slop))
        assertFalse(touchLeftView(119f, 47f, width, height, slop))
    }

    @Test
    fun fingerWithinTheSlopStillCounts() {
        // The platform keeps a button pressed this close to its edge, so the squeeze stays too.
        assertFalse(touchLeftView(-8f, 24f, width, height, slop))
        assertFalse(touchLeftView(60f, -8f, width, height, slop))
        assertFalse(touchLeftView(127f, 24f, width, height, slop))
        assertFalse(touchLeftView(60f, 55f, width, height, slop))
    }

    @Test
    fun fingerPastTheSlopHasLeft() {
        assertTrue(touchLeftView(-8.5f, 24f, width, height, slop))
        assertTrue(touchLeftView(60f, -9f, width, height, slop))
        assertTrue(touchLeftView(128f, 24f, width, height, slop))
        assertTrue(touchLeftView(60f, 56f, width, height, slop))
    }
}
