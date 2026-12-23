package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class BarAwareScrollViewTest {

    @Test
    fun alreadyInViewStaysPut() =
        assertEquals(0, scrollDelta(top = 300, bottom = 400, visibleTop = 100, visibleBottom = 900))

    @Test
    fun belowComesUpToTheVisibleBottom() =
        assertEquals(150, scrollDelta(top = 950, bottom = 1050, visibleTop = 100, visibleBottom = 900))

    @Test
    fun aboveComesDownToTheVisibleTop() =
        assertEquals(-60, scrollDelta(top = 40, bottom = 140, visibleTop = 100, visibleBottom = 900))

    @Test
    fun tallerThanTheSpaceShowsItsNearEdge() {
        assertEquals(100, scrollDelta(top = 200, bottom = 1200, visibleTop = 100, visibleBottom = 900))
        assertEquals(-100, scrollDelta(top = -200, bottom = 800, visibleTop = 100, visibleBottom = 900))
        assertEquals(0, scrollDelta(top = 0, bottom = 1000, visibleTop = 100, visibleBottom = 900))
    }
}
