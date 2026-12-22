package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContainerBackTest {

    private val width = 1000
    private val margin = 20f

    @Test
    fun aBackGestureThatHasNotMovedLeavesThePageAlone() {
        val pose = backPose(0f, fromLeft = true, width = width, dy = 0f, edgeMargin = margin, maxRadius = 80f)
        assertEquals(1f, pose.scale, 0f)
        assertEquals(0f, pose.translationX, 0f)
        assertEquals(0f, pose.translationY, 0f)
        assertEquals(0f, pose.cornerRadius, 0f)
    }

    @Test
    fun aFullGestureShrinksThePageToTheBackScaleWithRoundCorners() {
        val pose = backPose(1f, fromLeft = true, width = width, dy = 0f, edgeMargin = margin, maxRadius = 80f)
        assertEquals(Motion.BACK_SCALE, pose.scale, 1e-6f)
        assertEquals(80f, pose.cornerRadius, 1e-6f)
    }

    @Test
    fun thePageMovesAwayFromTheEdgeTheThumbStartedAt() {
        val left = backPose(1f, fromLeft = true, width = width, dy = 0f, edgeMargin = margin, maxRadius = 80f)
        val right = backPose(1f, fromLeft = false, width = width, dy = 0f, edgeMargin = margin, maxRadius = 80f)
        assertTrue(left.translationX > 0f)
        assertEquals(-left.translationX, right.translationX, 1e-6f)
        // The shrunk page's far edge stops edgeMargin short of the screen edge.
        val shrunkHalf = width * Motion.BACK_SCALE / 2f
        assertEquals(width - margin, width / 2f + left.translationX + shrunkHalf, 1e-3f)
    }

    @Test
    fun theThumbsVerticalTravelMovesThePageALittleAndNoFurtherThanTheMargin() {
        val down = backPose(1f, fromLeft = true, width = width, dy = 400f, edgeMargin = margin, maxRadius = 80f)
        assertTrue(down.translationY in 0f..margin)
        val up = backPose(1f, fromLeft = true, width = width, dy = -400f, edgeMargin = margin, maxRadius = 80f)
        assertEquals(-down.translationY, up.translationY, 1e-6f)
    }

    @Test
    fun progressOutsideTheRangeIsHeldToIt() {
        val over = backPose(2f, fromLeft = true, width = width, dy = 0f, edgeMargin = margin, maxRadius = 80f)
        assertEquals(Motion.BACK_SCALE, over.scale, 1e-6f)
        val under = backPose(-1f, fromLeft = true, width = width, dy = 0f, edgeMargin = margin, maxRadius = 80f)
        assertEquals(1f, under.scale, 0f)
    }

    @Test
    fun theTransformRunsOnlyFromMatchesWithTheFlagOnAndAnimations() {
        assertTrue(useContainerTransform(flag = true, motion = true, fromMatches = true, restored = false))
        assertFalse(useContainerTransform(flag = false, motion = true, fromMatches = true, restored = false))
        assertFalse(useContainerTransform(flag = true, motion = false, fromMatches = true, restored = false))
        assertFalse(useContainerTransform(flag = true, motion = true, fromMatches = false, restored = false))
        // Rebuilt after process death there is no card to grow from.
        assertFalse(useContainerTransform(flag = true, motion = true, fromMatches = true, restored = true))
    }

    @Test
    fun eachFamilyHasItsOwnTransitionName() {
        assertEquals("family_Data/AI", familyTransitionName("Data/AI"))
    }
}
