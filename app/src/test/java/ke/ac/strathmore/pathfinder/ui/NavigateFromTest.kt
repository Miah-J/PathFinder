package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigateFromTest {

    private val matches = 1
    private val family = 2

    @Test
    fun aTapOnTheCurrentScreenNavigates() {
        assertTrue(shouldNavigate(currentId = matches, sourceId = matches))
    }

    @Test
    fun aSecondTapAfterTheScreenHasLeftDoesNothing() {
        // The first tap already moved to Career family; Matches is still on screen in its exit transition.
        assertFalse(shouldNavigate(currentId = family, sourceId = matches))
    }

    @Test
    fun noCurrentScreenMeansNoNavigation() {
        assertFalse(shouldNavigate(currentId = null, sourceId = matches))
    }
}
