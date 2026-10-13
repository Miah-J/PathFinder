package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    // ---- Redrawing only what changed ----

    private val results = listOf(Recommendation("Data/AI", 64), Recommendation("Web Developer", 60))
    private val profile = Profile("bachelor", 2, setOf("Python", "SQL", "JavaScript"))
    private fun model(
        results: List<Recommendation> = this.results,
        profile: Profile? = this.profile,
        resultsFrom: Long? = null
    ) = MatchesModel(MatchesUi.Shown, results, profile, resultsFrom, hasEarlierRun = true)

    private fun run(createdAt: Long, syncedAt: Long? = null) = RunEntity(
        uuid = "u$createdAt", createdAt = createdAt, skillCount = 3, topLabel = "Data/AI", topScore = 64,
        resultsJson = "[]", profileJson = "{}", syncedAt = syncedAt
    )

    @Test
    fun syncStampOnTheShownRunChangesNothing() {
        // The study sync stamps syncedAt after every run; the screen shows nothing of it, so nothing redraws.
        val before = model(resultsFrom = resultsFromFor(listOf(run(100)), online = false))
        val after = model(resultsFrom = resultsFromFor(listOf(run(100, syncedAt = 200)), online = false))
        assertEquals(before, after)
        assertEquals(ResultsChange.NONE, resultsChange(before, after))
    }

    @Test
    fun resultsFromShowsOnlyOfflineAndUsesTheNewestRun() {
        assertNull(resultsFromFor(listOf(run(300), run(100)), online = true))
        assertEquals(300L, resultsFromFor(listOf(run(300), run(100)), online = false))
        assertNull(resultsFromFor(emptyList(), online = false))
    }

    @Test
    fun goingOfflineUpdatesTheHeaderOnly() {
        // An open row keeps its place and state when only "Results from" appears or goes.
        assertEquals(ResultsChange.HEADER_ONLY, resultsChange(model(), model(resultsFrom = 100L)))
        assertEquals(ResultsChange.HEADER_ONLY, resultsChange(model(resultsFrom = 100L), model()))
    }

    @Test
    fun answersChangingSinceTheRunUpdatesTheHeaderOnly() {
        // Editing answers on Profile shows or hides the banner; open rows keep their state.
        val changed = model().copy(answersChanged = true)
        assertEquals(ResultsChange.HEADER_ONLY, resultsChange(model(), changed))
        assertEquals(ResultsChange.HEADER_ONLY, resultsChange(changed, model()))
        assertEquals(ResultsChange.NONE, resultsChange(changed, changed.copy()))
    }

    @Test
    fun newResultsOrAnswersRedrawEverything() {
        assertEquals(ResultsChange.ALL, resultsChange(null, model()))
        assertEquals(ResultsChange.ALL, resultsChange(model(), model(results = results.reversed())))
        // A re-run can bring the same scores from different answers; the subtitle and chips change.
        assertEquals(ResultsChange.ALL, resultsChange(model(), model(profile = profile.copy(years = 3))))
    }

    // ---- A first run lost with the app ----

    @Test
    fun restoredFirstRunWithNothingSavedGoesBackToSkills() {
        assertTrue(lostFirstRun(restoredRun = true, ui = MatchesUi.Empty, hasEarlierRun = false))
    }

    @Test
    fun restoredRunWithResultsOrNotRestoredStays() {
        // A returning user's lost re-run shows the earlier results.
        assertFalse(lostFirstRun(restoredRun = true, ui = MatchesUi.Shown, hasEarlierRun = true))
        // Opened from the tab bar, or rebuilt after Career family: "No matches yet" is right.
        assertFalse(lostFirstRun(restoredRun = false, ui = MatchesUi.Empty, hasEarlierRun = false))
        // A rotation keeps the run going.
        assertFalse(lostFirstRun(restoredRun = true, ui = MatchesUi.Loading(1), hasEarlierRun = false))
    }
}
