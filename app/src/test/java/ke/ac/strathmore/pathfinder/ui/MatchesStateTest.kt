package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import ke.ac.strathmore.pathfinder.R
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
    fun matchesChangesTheNavBarOnlyWhileItIsTheCurrentScreen() {
        assertTrue(matchesOwnsNavBar(R.id.matchesFragment))
        // A back swipe from Career family that is let go builds Matches for its preview and starts it, but Career
        // family stays the current screen: the bar must stay away.
        assertFalse(matchesOwnsNavBar(R.id.familyFragment))
        assertFalse(matchesOwnsNavBar(null))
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
    fun theUpdateButtonChangingStateUpdatesTheHeaderOnly() {
        // A draft can drop from 3 skills to 2 while it stays changed: the banner stays, its button and reason change.
        val changed = model().copy(answersChanged = true)
        val blocked = changed.copy(updateBlock = UpdateBlocker.NEED_SKILLS)
        assertEquals(ResultsChange.HEADER_ONLY, resultsChange(changed, blocked))
        assertEquals(ResultsChange.HEADER_ONLY, resultsChange(blocked, changed))
        val offline = blocked.copy(updateBlock = UpdateBlocker.OFFLINE)
        assertEquals(ResultsChange.HEADER_ONLY, resultsChange(blocked, offline))
        assertEquals(ResultsChange.NONE, resultsChange(blocked, blocked.copy()))
    }

    @Test
    fun newResultsOrAnswersRedrawEverything() {
        assertEquals(ResultsChange.ALL, resultsChange(null, model()))
        assertEquals(ResultsChange.ALL, resultsChange(model(), model(results = results.reversed())))
        // A re-run can bring the same scores from different answers; the subtitle and chips change.
        assertEquals(ResultsChange.ALL, resultsChange(model(), model(profile = profile.copy(years = 3))))
    }

    // ---- The banner's "Update my matches" ----

    private val twoSkills = profile.copy(skills = setOf("Python", "SQL"))

    @Test
    fun bannerUpdateRunsWithEnoughSkillsOnline() {
        assertNull(bannerBlocker(profile, online = true))
    }

    @Test
    fun bannerUpdateWaitsForTheSkillMinimum() {
        // Editing can leave fewer skills than a run needs; the banner holds to the rule Profile does.
        assertEquals(UpdateBlocker.NEED_SKILLS, bannerBlocker(twoSkills, online = true))
        assertEquals(UpdateBlocker.NEED_SKILLS, bannerBlocker(profile.copy(skills = emptySet()), online = true))
        // Too few skills is the more fixable reason, so it wins over offline.
        assertEquals(UpdateBlocker.NEED_SKILLS, bannerBlocker(twoSkills, online = false))
    }

    @Test
    fun bannerUpdateWaitsForAConnection() {
        assertEquals(UpdateBlocker.OFFLINE, bannerBlocker(profile, online = false))
    }

    @Test
    fun bannerUpdateNeedsBothAnswers() {
        assertEquals(UpdateBlocker.NEED_ANSWERS, bannerBlocker(profile.copy(educationId = null), online = true))
        assertEquals(UpdateBlocker.NEED_ANSWERS, bannerBlocker(profile.copy(years = null), online = true))
    }

    @Test
    fun changedAnswersCarryTheBannersBlockerIntoTheModel() {
        val shown = model()
        assertEquals(
            shown.copy(answersChanged = true, updateBlock = UpdateBlocker.NEED_SKILLS),
            shown.withBanner(twoSkills, draftChanged = true, online = true)
        )
        assertEquals(
            shown.copy(answersChanged = true, updateBlock = UpdateBlocker.OFFLINE),
            shown.withBanner(profile, draftChanged = true, online = false)
        )
        assertEquals(shown.copy(answersChanged = true), shown.withBanner(profile, draftChanged = true, online = true))
    }

    @Test
    fun unchangedAnswersShowNoBannerAndNoBlocker() {
        // Without a banner there is no button to hold back, so the model carries no reason either.
        assertEquals(model(), model().withBanner(twoSkills, draftChanged = false, online = false))
    }

    @Test
    fun onlyShownResultsCarryTheBanner() {
        // Saving the run marks the draft unchanged while "Ranking" still shows; that flip must not make a new model.
        val loading = model().copy(ui = MatchesUi.Loading(2))
        val whileChanged = loading.withBanner(twoSkills, draftChanged = true, online = false)
        assertFalse(whileChanged.answersChanged)
        assertNull(whileChanged.updateBlock)
        assertEquals(whileChanged, loading.withBanner(profile, draftChanged = false, online = true))
        // The reveal of a new run draws results for the answers just saved, so it carries no banner either.
        val revealing = model().copy(ui = MatchesUi.Revealing)
        assertFalse(revealing.withBanner(profile, draftChanged = true, online = true).answersChanged)
        assertTrue(model().withBanner(profile, draftChanged = true, online = true).answersChanged)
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

    // ---- What the error state blames ----

    @Test
    fun aFailureWithNoConnectionKeepsTheConnectionCopy() {
        assertEquals(FailureCopy.OFFLINE, failureCopy(MatchesUi.Failed(hasEarlier = false), online = false))
    }

    @Test
    fun aFailureWhileOnlineDoesNotBlameTheStudentsInternet() {
        assertEquals(FailureCopy.SERVER, failureCopy(MatchesUi.Failed(hasEarlier = true), online = true))
    }

    @Test
    fun onlyAFailureHasErrorCopy() {
        // So a connection change on the results redraws nothing (the model stays equal).
        assertNull(failureCopy(MatchesUi.Shown, online = false))
        assertNull(failureCopy(MatchesUi.Loading(1), online = true))
        assertNull(failureCopy(MatchesUi.Shown, online = true, modelDamaged = true))
    }

    @Test
    fun aDamagedModelSaysSoWhateverTheConnection() {
        for (online in listOf(true, false)) {
            assertEquals(FailureCopy.MODEL, failureCopy(MatchesUi.Failed(hasEarlier = false), online, modelDamaged = true))
        }
    }
    // ---- Matching on the phone (play): no loading state unless the run is slow ----

    @Test
    fun aLocalRunShowsNothingUntilItsGraceIsOver() {
        assertEquals(
            MatchesUi.Pending,
            reduce(MatchState.Running(0), hasEarlier = false, revealed = false, local = true, graceOver = false)
        )
        assertEquals(
            MatchesUi.Loading(1),
            reduce(MatchState.Running(1), hasEarlier = false, revealed = false, local = true, graceOver = true)
        )
    }

    @Test
    fun aLocalRunWaitsForTheScreenTransitionBeforeItsReveal() {
        assertEquals(
            MatchesUi.Pending,
            reduce(MatchState.Done, hasEarlier = false, revealed = false, local = true, entered = false)
        )
        assertEquals(
            MatchesUi.Revealing,
            reduce(MatchState.Done, hasEarlier = false, revealed = false, local = true, entered = true)
        )
        // Already drawn: a later visit shows the results whatever the transition is doing.
        assertEquals(
            MatchesUi.Shown,
            reduce(MatchState.Done, hasEarlier = true, revealed = true, local = true, entered = false)
        )
    }

    @Test
    fun aRemoteRunIgnoresTheGraceAndTheTransition() {
        assertEquals(
            MatchesUi.Loading(0),
            reduce(MatchState.Running(0), hasEarlier = false, revealed = false, graceOver = false, entered = false)
        )
        assertEquals(
            MatchesUi.Revealing,
            reduce(MatchState.Done, hasEarlier = false, revealed = false, graceOver = false, entered = false)
        )
    }

    @Test
    fun pendingKeepsTheBarAwayAndBackCancels() {
        assertFalse(navBarShownFor(MatchesUi.Pending))
        assertTrue(handlesBack(MatchesUi.Pending))
    }
    @Test
    fun theTrunkStartsAtOnceAfterPendingAndWaitsAfterLoading() {
        // Pending already shows "Your matches" and "You", which came in with the screen.
        assertEquals(0L, trunkDelayAfter(MatchesUi.Pending))
        assertEquals(Motion.TRUNK_DELAY, trunkDelayAfter(MatchesUi.Loading(2)))
        assertEquals(Motion.TRUNK_DELAY, trunkDelayAfter(null))
    }

    @Test
    fun aFastLocalRunGoesStraightToOneReveal() {
        // What Matches sees for a first run on the phone: the steps and the result arrive within the grace and while
        // the screen is still sliding in, then the transition ends. The loading state never shows, and the route
        // draws itself once (startReveal says "Your map is ready" once per Revealing).
        data class Tick(val state: MatchState, val graceOver: Boolean, val entered: Boolean, val revealed: Boolean)
        val ticks = listOf(
            Tick(MatchState.Running(0), graceOver = false, entered = false, revealed = false),
            Tick(MatchState.Running(1), graceOver = false, entered = false, revealed = false),
            Tick(MatchState.Running(2), graceOver = false, entered = false, revealed = false),
            Tick(MatchState.Done, graceOver = false, entered = false, revealed = false),
            Tick(MatchState.Done, graceOver = true, entered = false, revealed = false),
            Tick(MatchState.Done, graceOver = true, entered = true, revealed = false),
            Tick(MatchState.Done, graceOver = true, entered = true, revealed = true)
        )
        val screens = ticks.map {
            reduce(it.state, hasEarlier = it.revealed, revealed = it.revealed, local = true,
                graceOver = it.graceOver, entered = it.entered)
        }.zipWithNext().filter { (a, b) -> a != b }.map { it.second }
        assertEquals(listOf(MatchesUi.Revealing, MatchesUi.Shown), screens)
    }
}
