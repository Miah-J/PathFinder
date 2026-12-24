package ke.ac.strathmore.pathfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which look each row of the progress card gets, and when its check pops. */
class MatchesLoadingTest {

    private fun card(step: Int) = (0..2).map { stepStatus(it, step) }
    private fun pops(step: Int, shownStep: Int) = (0..2).filter { stepJustFinished(it, step, shownStep) }

    @Test
    fun `steps before the current one are done and later ones wait`() {
        assertEquals(listOf(StepStatus.CURRENT, StepStatus.WAITING, StepStatus.WAITING), card(0))
        assertEquals(listOf(StepStatus.DONE, StepStatus.CURRENT, StepStatus.WAITING), card(1))
        assertEquals(listOf(StepStatus.DONE, StepStatus.DONE, StepStatus.DONE), card(3))
    }

    @Test
    fun `a check pops once, when its step finishes`() {
        assertEquals(listOf(0), pops(step = 1, shownStep = 0))
        assertEquals(emptyList<Int>(), pops(step = 1, shownStep = 1))
        assertEquals(listOf(1, 2), pops(step = 3, shownStep = 1))
    }

    @Test
    fun `nothing pops when the card first appears part way through`() {
        assertEquals(emptyList<Int>(), pops(step = 2, shownStep = -1))
    }
}
