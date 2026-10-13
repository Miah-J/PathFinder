package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchesStateTest {

    @Test
    fun runningStepShowsLoadingAtThatStep() {
        assertEquals(MatchesUi.Loading(1), reduce(MatchState.Running(1), hasEarlier = false, revealed = false))
    }

    @Test
    fun doneBeforeRevealIsRevealing() {
        assertEquals(MatchesUi.Revealing, reduce(MatchState.Done, hasEarlier = true, revealed = false))
    }

    @Test
    fun doneAfterRevealIsShown() {
        // Coming back to Matches from another tab must not replay the route drawing.
        assertEquals(MatchesUi.Shown, reduce(MatchState.Done, hasEarlier = true, revealed = true))
    }

    @Test
    fun failedFirstRunHidesOpenEarlier() {
        assertEquals(
            MatchesUi.Failed(hasEarlier = false),
            reduce(MatchState.Failed("offline"), hasEarlier = false, revealed = false)
        )
    }

    @Test
    fun failedWithEarlierRunOffersIt() {
        assertEquals(
            MatchesUi.Failed(hasEarlier = true),
            reduce(MatchState.Failed("offline"), hasEarlier = true, revealed = false)
        )
    }

    @Test
    fun idleShowsEarlierResultsOrTheEmptyState() {
        assertEquals(MatchesUi.Shown, reduce(MatchState.Idle, hasEarlier = true, revealed = false))
        assertEquals(MatchesUi.Empty, reduce(MatchState.Idle, hasEarlier = false, revealed = false))
    }

    @Test
    fun cancelOnFirstRunReturnsToSkills() {
        assertEquals(CancelAction.BACK_TO_SKILLS, onCancel(hasEarlier = false))
    }

    @Test
    fun cancelWithEarlierShowsEarlier() {
        assertEquals(CancelAction.SHOW_EARLIER, onCancel(hasEarlier = true))
    }

    @Test
    fun navBarStaysAwayWhileMatchingAndAfterAFailure() {
        assertFalse(navBarShownFor(MatchesUi.Loading(0)))
        // The reveal brings it in itself, after the route reaches its third family.
        assertFalse(navBarShownFor(MatchesUi.Revealing))
        assertFalse(navBarShownFor(MatchesUi.Failed(hasEarlier = true)))
        assertTrue(navBarShownFor(MatchesUi.Shown))
        assertTrue(navBarShownFor(MatchesUi.Empty))
    }

    @Test
    fun backCancelsWhileLoadingAndLeavesTheErrorWhenFailed() {
        assertTrue(handlesBack(MatchesUi.Loading(2)))
        // A failed first run must go back to Skills, not close the app from an empty Matches.
        assertTrue(handlesBack(MatchesUi.Failed(hasEarlier = false)))
        assertFalse(handlesBack(MatchesUi.Revealing))
        assertFalse(handlesBack(MatchesUi.Shown))
        assertFalse(handlesBack(MatchesUi.Empty))
    }
}
