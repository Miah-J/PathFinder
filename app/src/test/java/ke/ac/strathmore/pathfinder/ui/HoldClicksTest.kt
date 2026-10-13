package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldClicksTest {

    private val clicks = HoldClicks()

    @Test
    fun aTapSteps() {
        clicks.pressed()
        assertTrue(clicks.click())
    }

    @Test
    fun theReleaseThatEndsAHoldDoesNotStep() {
        clicks.pressed()
        clicks.repeated()
        assertFalse(clicks.click())
        // ...and only that one release: the next click is a real one.
        assertTrue(clicks.click())
    }

    @Test
    fun aHoldEndedWithoutAClickLeavesTheNextClickAlone() {
        // CANCEL, sliding off the button, or the button disabled at 0 or 50: no click follows the hold, so a later
        // keyboard, Switch Access or TalkBack click must still step.
        clicks.pressed()
        clicks.repeated()
        clicks.ended()
        assertTrue(clicks.click())
    }

    @Test
    fun anAccessibilityClickWithNoTouchSteps() {
        assertTrue(clicks.click())
    }
}
