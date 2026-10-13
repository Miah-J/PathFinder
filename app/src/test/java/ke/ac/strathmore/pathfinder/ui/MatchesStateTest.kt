package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import org.junit.Assert.assertEquals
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
}
